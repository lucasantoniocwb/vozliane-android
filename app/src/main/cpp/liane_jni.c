/*
 * Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Ponte JNI: front-end Liane (Kotlin) -> motor MBROLA (nativo, base br4).
 *
 *  1. ENTREGA EM FLUXO. Ha' um par escrever/ler: o Kotlin escreve os comandos e
 *     depois puxa o audio em blocos, entregando cada bloco ao sistema assim que
 *     ele fica pronto. O MBROLA calcula sob demanda dentro do readtype, de modo
 *     que o primeiro bloco sai quase imediatamente, e a fala pode ser
 *     abandonada entre um bloco e outro.
 *
 *  2. SEM ALOCACAO POR ELOCUCAO. O bloco .pho chega como vetor de bytes, e nao
 *     como cadeia, sem a conversao para UTF-8 do GetStringUTFChars. O audio e'
 *     depositado num vetor de bytes fornecido pelo Kotlin, reaproveitado entre
 *     chamadas.
 *
 *  3. INICIALIZACAO IDEMPOTENTE. Toda inicializacao fecha o motor anterior
 *     antes, na ordem certa: o banco e' lido por saltos durante toda a vida do
 *     motor, e desfazer o mapeamento com o fluxo ainda aberto derrubaria o
 *     processo.
 */
#include <jni.h>
#include <string.h>
#include <stdlib.h>
#include <stdio.h>
#include <unistd.h>
#include <sys/mman.h>
#include "common.h"
#include "incdll.h"
#include "parser_export.h"
#include "onechannel.h"

extern FILE* mbr_preset_database;

/* ------------------------------------------------------------ estado do modulo */

static void  *g_map      = NULL;   /* inicio do mapeamento, alinhado a pagina */
static size_t g_map_len  = 0;      /* tamanho do mapeamento */
static FILE  *g_mem_file = NULL;   /* fluxo de memoria, enquanto nos pertence */
static int    g_inited   = 0;      /* motor aberto? */

static char  *g_pho      = NULL;   /* copia do bloco .pho, reaproveitada */
static size_t g_pho_cap  = 0;
static short *g_blk      = NULL;   /* bloco de amostras, reaproveitado */
static int    g_blk_cap  = 0;

static void soltar_mapeamento(void)
{
    if (g_mem_file) { fclose(g_mem_file); g_mem_file = NULL; }
    if (g_map)      { munmap(g_map, g_map_len); g_map = NULL; g_map_len = 0; }
}

/*
 * Fecha o motor, se aberto, e so' entao solta o mapeamento. A ordem importa: o
 * close_MBR fecha o fluxo do banco, que aponta para dentro do mapeamento.
 */
static void fechar_tudo(void)
{
    if (g_inited) { close_MBR(); g_inited = 0; g_mem_file = NULL; }
    soltar_mapeamento();
    mbr_preset_database = NULL;
}

/* ------------------------------------------------------------ inicializacao */

JNIEXPORT jint JNICALL
Java_io_github_lucasantoniocwb_vozliane_MbrolaNative_nativeInit(JNIEnv *env, jclass cls, jstring dbPath)
{
    const char *path;
    int rc;

    fechar_tudo();

    path = (*env)->GetStringUTFChars(env, dbPath, NULL);
    if (!path) return -1;
    rc = init_MBR((char*)path);
    (*env)->ReleaseStringUTFChars(env, dbPath, path);
    if (rc >= 0) { g_inited = 1; setNoError_MBR(1); }  /* tolera difones ausentes */
    return rc;
}

JNIEXPORT jint JNICALL
Java_io_github_lucasantoniocwb_vozliane_MbrolaNative_nativeInitFd(JNIEnv *env, jclass cls,
                                                jint fd, jlong offset, jlong length)
{
    long pagina;
    long long base;
    size_t desloc;
    unsigned char *inicio;
    int rc;

    if (fd < 0 || length <= 0) return -1;

    fechar_tudo();

    pagina = sysconf(_SC_PAGESIZE);
    if (pagina <= 0) pagina = 4096;

    /* mmap exige deslocamento multiplo do tamanho de pagina: mapeia-se a partir
     * do multiplo imediatamente anterior e soma-se a diferenca ao ponteiro. */
    base   = ((long long) offset / pagina) * pagina;
    desloc = (size_t)(offset - base);

    g_map_len = (size_t) length + desloc;
    g_map = mmap(NULL, g_map_len, PROT_READ, MAP_PRIVATE, fd, (off_t) base);
    if (g_map == MAP_FAILED) { g_map = NULL; g_map_len = 0; return -1; }

    /*
     * MADV_RANDOM, e nao MADV_WILLNEED.
     *
     * O WILLNEED mandaria o nucleo ler a base INTEIRA adiantado, 5 MB, antes de o
     * primeiro som sair. O acesso a um banco de difones e' salteado por natureza:
     * uma frase toca umas poucas dezenas de difones espalhados pelo arquivo. O
     * RANDOM diz exatamente isso ao nucleo, que traz so' as paginas pedidas, sem
     * leitura adiantada desperdicada.
     */
    madvise(g_map, g_map_len, MADV_RANDOM);

    inicio = (unsigned char*) g_map + desloc;

    g_mem_file = fmemopen((void*) inicio, (size_t) length, "rb");
    if (!g_mem_file) { soltar_mapeamento(); return -1; }

    mbr_preset_database = g_mem_file;
    rc = init_MBR("br4");
    if (rc < 0) { mbr_preset_database = NULL; soltar_mapeamento(); return rc; }

    /* A partir daqui o fluxo pertence ao motor, que o fecha em close_MBR. */
    g_mem_file = NULL;
    g_inited = 1;
    setNoError_MBR(1);
    return rc;
}

JNIEXPORT jint JNICALL
Java_io_github_lucasantoniocwb_vozliane_MbrolaNative_nativeFreq(JNIEnv *env, jclass cls) { return getFreq_MBR(); }

JNIEXPORT void JNICALL
Java_io_github_lucasantoniocwb_vozliane_MbrolaNative_nativeReset(JNIEnv *env, jclass cls)
{ if (g_inited) reset_MBR(); }

JNIEXPORT void JNICALL
Java_io_github_lucasantoniocwb_vozliane_MbrolaNative_nativeClose(JNIEnv *env, jclass cls)
{
    fechar_tudo();
    if (g_pho) { free(g_pho); g_pho = NULL; g_pho_cap = 0; }
    if (g_blk) { free(g_blk); g_blk = NULL; g_blk_cap = 0; }
}

JNIEXPORT void JNICALL
Java_io_github_lucasantoniocwb_vozliane_MbrolaNative_nativeSetVolume(JNIEnv *env, jclass cls, jfloat ratio)
{ setVolumeRatio_MBR(ratio); }

/* ------------------------------------------------------------------- sintese */

/*
 * Escreve o bloco de comandos. Recebe bytes crus, ja' na pagina de codigo em que
 * o motor os espera: nao ha conversao de codificacao, e portanto nao ha a copia
 * extra que o GetStringUTFChars impunha.
 */
JNIEXPORT jint JNICALL
Java_io_github_lucasantoniocwb_vozliane_MbrolaNative_nativeWrite(JNIEnv *env, jclass cls,
                                               jbyteArray pho, jint len)
{
    size_t prec;

    if (!g_inited || len < 0) return -1;

    prec = (size_t) len + 8;
    if (prec > g_pho_cap) {
        char *novo = (char*) realloc(g_pho, prec);
        if (!novo) return -1;
        g_pho = novo; g_pho_cap = prec;
    }
    if (len > 0)
        (*env)->GetByteArrayRegion(env, pho, 0, len, (jbyte*) g_pho);
    memcpy(g_pho + len, "\n#\n", 4);          /* marca de descarga, com o zero final */

    return write_MBR(g_pho);
}

/*
 * Le' o proximo bloco de audio. Devolve o numero de BYTES depositados em destino
 * (sempre par: amostras de 16 bits), zero quando a fala terminou, negativo em
 * erro. O motor calcula sob demanda: e' esta chamada que faz o trabalho, e por
 * isso o primeiro bloco sai sem esperar o resto.
 */
JNIEXPORT jint JNICALL
Java_io_github_lucasantoniocwb_vozliane_MbrolaNative_nativeRead(JNIEnv *env, jclass cls,
                                              jbyteArray destino, jint maxBytes)
{
    int amostras, got;

    if (!g_inited || maxBytes < 2) return -1;

    amostras = maxBytes / 2;
    if (amostras > g_blk_cap) {
        short *novo = (short*) realloc(g_blk, (size_t) amostras * sizeof(short));
        if (!novo) return -1;
        g_blk = novo; g_blk_cap = amostras;
    }

    got = readtype_MBR(g_blk, amostras, LIN16);
    if (got <= 0) return 0;

    (*env)->SetByteArrayRegion(env, destino, 0, got * 2, (const jbyte*) g_blk);
    return got * 2;
}
