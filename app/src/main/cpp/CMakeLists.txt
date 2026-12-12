# Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
# SPDX-License-Identifier: AGPL-3.0-or-later
cmake_minimum_required(VERSION 3.22.1)
project(liane C)

set(MB ${CMAKE_CURRENT_SOURCE_DIR}/mbrola)
include_directories(
    ${MB}/Engine ${MB}/Database ${MB}/Parser ${MB}/Misc ${MB}/LibOneChannel)

# LIBRARY = modo biblioteca do MBROLA (sintese guiada pela leitura de amostras).
# LITTLE_ENDIAN = as quatro arquiteturas do Android. ROMDATABASE_* = mesma configuracao do build padrao.
add_definitions(-DLIBRARY -DLITTLE_ENDIAN -DROMDATABASE_STORE -DROMDATABASE_INIT -DNDEBUG)

add_library(liane SHARED
    liane_jni.c
    ${MB}/Engine/mbrola.c ${MB}/Engine/diphone.c
    ${MB}/Parser/phone.c ${MB}/Parser/parser_input.c ${MB}/Parser/input_file.c
    ${MB}/Parser/phonbuff.c ${MB}/Parser/input_fifo.c ${MB}/Parser/fifo.c
    ${MB}/Misc/audio.c ${MB}/Misc/vp_error.c ${MB}/Misc/mbralloc.c ${MB}/Misc/common.c ${MB}/Misc/g711.c
    ${MB}/Database/database.c ${MB}/Database/database_old.c ${MB}/Database/diphone_info.c
    ${MB}/Database/little_big.c ${MB}/Database/hash_tab.c ${MB}/Database/zstring_list.c
    ${MB}/Database/rom_handling.c ${MB}/Database/rom_database.c
    ${MB}/LibOneChannel/onechannel.c)

# O codigo do MBROLA e' C89 antigo; os avisos de estilo sao silenciados. Nao ha
# declaracao implicita nem ponteiro de funcao incompativel (ver
# mbrola/MODIFICACOES.md), e por isso a otimizacao entre unidades de traducao pode
# ser usada com seguranca.
target_compile_options(liane PRIVATE
    -O2 -w
    -flto=thin
    -ffunction-sections -fdata-sections
    -fvisibility=hidden)          # so' os simbolos marcados com JNIEXPORT saem

target_link_options(liane PRIVATE
    -flto=thin
    -Wl,--gc-sections              # descarta o codigo nao alcancado
    -Wl,--strip-all
    -Wl,--build-id=none
    -Wl,-z,max-page-size=16384)    # aparelhos com pagina de 16 KB (Android 15+)

# Nenhuma chamada de registro e' feita: libm basta.
target_link_libraries(liane m)
