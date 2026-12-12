// Copyright (C) 2006-2007 Serpro - Servico Federal de Processamento de Dados
// Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira
// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.lucasantoniocwb.vozliane

// Porte para Kotlin do tradutor de português do LianeTTS (Serpro), de José Antonio
// Borges, distribuído sob a GNU LGPL. O tradutor fonético original foi criado em 1987
// por Alexandre Plastino de Carvalho, Sylvia de Oliveira e Cruz e Veronica Lourenço de
// Herval Costa, e adaptado para o DOSVOX em 1994.
// String 1-based, bytes CP1252. As tabelas de caixa estão em Cp.kt.
import java.io.File

fun plen(s: String) = s.length
fun pch(s: String, i: Int): Char = if (i in 1..s.length) s[i-1] else '\u0000'
fun pcopy(s: String, index: Int, count: Int): String {
    var i = index; var c = count; val l = s.length
    if (i < 1) i = 1
    if (c < 0) c = 0
    if (i > l) return ""
    var end = i - 1 + c; if (end > l) end = l
    return s.substring(i-1, end)
}
fun ppos(sub: String, s: String): Int { if (sub.isEmpty()) return 0; val k = s.indexOf(sub); return if (k < 0) 0 else k+1 }
fun pdelete(s: String, index: Int, count: Int): String {
    if (index < 1 || index > s.length || count <= 0) return s
    var end = index-1+count; if (end > s.length) end = s.length
    return s.substring(0, index-1) + s.substring(end)
}
fun ptrim(s: String): String { var a=0; var b=s.length; while(a<b && s[a].code<=32) a++; while(b>a && s[b-1].code<=32) b--; return s.substring(a,b) }
fun linhasLatin1(bytes: ByteArray): List<String> {
    val t = bytes.toString(Charsets.ISO_8859_1)
    val out = ArrayList<String>()
    for (raw in t.split("\n")) { var l=raw; if (l.endsWith("\r")) l=l.substring(0,l.length-1); out.add(l) }
    if (out.isNotEmpty() && t.endsWith("\n")) out.removeAt(out.size-1)
    return out
}
fun readLatin1Lines(f: File): List<String> = linhasLatin1(f.readBytes())

// character sets as helper predicates (CP1252 code points)
object S {
    val vogal = "AEIOUÀÁÂÃÉÊÌÍÓÔÕÙÚÜaeiouàáâãéêìíóôõùúü"
    val consoante = "bcdfghjklmnpqrstvwxyzçñBCDFGHJKLMNPQRSTVWXYZÇÑ"
    val alfabeto = vogal + consoante
    val delimitadores = " ,:;.!?()"
    val pontuacoes = ".,?!;:() "
    val H = "Hh"; val RL = "RLrl"; val Sset = "Ss"
    val EI = "EIeiÉÍéí"; val AO = "AOaoÁÓáóÂÔâô"
    val LMNRZ = "LMNRZlmnrz"; val NRS = "NRSnrs"
    fun inA(c: Char) = alfabeto.indexOf(c) >= 0
    fun inCons(c: Char) = consoante.indexOf(c) >= 0
    fun inVog(c: Char) = vogal.indexOf(c) >= 0
}

// ============================ INIC (regras NRL) ============================
class Regra(val ce: String, val ctx: String, val cd: String, val fon: String)
object Inic {
    val regras = arrayOfNulls<ArrayList<Regra>>(256)
    private fun extrai(linha: String): Regra {
        var ce=StringBuilder(); var ctx=StringBuilder(); var cd=StringBuilder(); var fon=StringBuilder()
        var pos=1; val L=linha.length
        while (pos<=L) { if (linha[pos-1]=='(') break; ce.append(linha[pos-1]); pos++ }
        if (pos>L) return Regra(ce.toString(),"","","")
        pos++
        while (pos<=L) { if (linha[pos-1]==')') break; ctx.append(linha[pos-1]); pos++ }
        if (pos>L) return Regra(ce.toString(),ctx.toString(),"","")
        pos++
        while (pos<=L) { if (linha[pos-1]=='=') break; cd.append(linha[pos-1]); pos++ }
        if (pos>L) return Regra(ce.toString(),ctx.toString(),cd.toString(),"")
        pos++
        while (pos<=L) { if (linha[pos-1]=='|') break; fon.append(linha[pos-1]); pos++ }
        return Regra(ce.toString(),ctx.toString(),cd.toString(),fon.toString())
    }
    fun init(linhas: List<String>): Boolean {
        for (i in 0..255) regras[i]=null
        if (linhas.isEmpty()) return false
        for (linha in linhas) {
            if (linha!="" && linha[0]==';') continue
            val r=extrai(linha)
            val ind = if (r.ctx.isNotEmpty()) r.ctx[0].code and 0xFF else 0x20
            if (regras[ind]==null) regras[ind]=ArrayList()
            regras[ind]!!.add(r)
        }
        return true
    }
}

// ============================ EXCESSOES ============================
object Exc {
    val pal=ArrayList<String>(); val ali=ArrayList<String>()
    fun carrega(linhas: List<String>): Boolean {
        pal.clear(); ali.clear()
        if (linhas.isEmpty()) return false
        for (raw in linhas) {
            val texto=Cp.ansiUpper(raw)
            if (texto!="") {
                val t=texto+"|=|"; var p=StringBuilder(); var a=StringBuilder(); var i=1
                while (t[i-1]!='=') { p.append(t[i-1]); i++ }
                i++
                while (t[i-1]!='|') { a.append(t[i-1]); i++ }
                pal.add(p.toString()); ali.add(a.toString())
            }
        }
        val idx=(0 until pal.size).sortedWith(compareBy({ pal[it] }))
        val np=ArrayList<String>(); val na=ArrayList<String>()
        for (k in idx) { np.add(pal[k]); na.add(ali[k]) }
        pal.clear(); pal.addAll(np); ali.clear(); ali.addAll(na)
        return true
    }
    fun trata(input: String): String {
        var excessao=input; var removido=""
        while (true) {
            var esq=0; var dir=pal.size-1; var achou=false
            while (esq<=dir) {
                val meio=(esq+dir)/2; val cmp=excessao.compareTo(pal[meio])
                if (cmp==0) { excessao=ali[meio]; achou=true; break }
                else if (cmp>0) esq=meio+1 else dir=meio-1
            }
            if (achou) break
            if (excessao.isEmpty()) break
            val lf=excessao[excessao.length-1]
            if (lf=='S'||lf=='M') { removido=lf+removido; excessao=excessao.substring(0,excessao.length-1); if (excessao!="") continue else break }
            break
        }
        return excessao+removido
    }
}

// ============================ TONICA ============================
object Tonica {
    private const val VOG="aeiouywü"; private const val ACE="áâãàéêíóôõú"
    fun descobre(palavraIn: String): Int {
        var res=0; val palavra=Cp.ansiLower(palavraIn); var posAcento=0; var p=palavra.length
        while (p>=1) { val c=palavra[p-1]; if (ACE.indexOf(c)>=0) return p; if (posAcento==0 && VOG.indexOf(c)>=0) posAcento=p; p-- }
        if (posAcento==0) return 0
        var estado=0; p=palavra.length
        while (p>0) {
            val c=palavra[p-1]
            when (estado) {
                0 -> when { c=='a'||c=='e'||c=='o' -> { res=p; estado=1 }; c=='u' -> { res=p; estado=10 }; c=='i' -> { res=p; estado=20 }; c=='s' -> estado=0; c=='m'||c=='n' -> estado=40; else -> estado=30 }
                1 -> if (c=='u') estado=4 else if (VOG.indexOf(c)>=0) { res=p; p=0 } else estado=2
                2 -> when { c=='i'||c=='u' -> { res=p; estado=3 }; c=='a'||c=='e'||c=='o' -> { res=p; p=0 } }
                3 -> { if (c=='a'||c=='e'||c=='o') { res=p; p=0 } else if (c=='u') estado=5 else p=0 }
                4 -> { if (c=='g'||c=='q') { res=p+2; estado=2 } else { res=p+1; p=0 } }
                5 -> { if (c=='g'||c=='q') res=p+2 else res=p+1; p=0 }
                10 -> { if (c=='a'||c=='e'||c=='i'||c=='o') res=p; p=0 }
                20 -> { if (c=='a'||c=='e'||c=='o') res=p else if (c=='u') estado=21 else p=0 }
                21 -> { if (c=='g'||c=='q') res=p+2 else res=p+1; p=0 }
                30 -> if (VOG.indexOf(c)>=0) { res=p; p=0 }
                40 -> if (c=='i'||c=='o'||c=='u'||c=='y'||c=='w') { res=p; p=0 } else if (c=='a'||c=='e') { res=p; estado=1 } else estado=0
            }
            p--
        }
        return res
    }
}

// ============================ PREPROC ============================
object Preproc {
    val tabUnid=arrayOf("zero","um","dois","três","quatro","cinco","seis","sete","oito","nove")
    val tabDez=arrayOf("dez","onze","doze","treze","quatorze","quinze","dezesseis","dezessete","dezoito","dezenove")
    val tabDezena=arrayOf("","","vinte","trinta","quarenta","cinqüenta","sessenta","setenta","oitenta","noventa") // index 2..9
    val tabCentena=arrayOf("cem","cento","duzentos","trezentos","quatrocentos","quinhentos","seiscentos","setecentos","oitocentos","novecentos")
    val tabMil=arrayOf("trilhão ","bilhão ","milhão ","mil ","")
    val tabMils=arrayOf("trilhões ","bilhões ","milhões ","mil ","")
    const val E=" e "
    const val TRACO="traço"

    // Tabela de dispersao no lugar da varredura linear por palavra.
    // A guarda de existencia preserva a semantica original: vence a primeira ocorrencia.
    private val abrevMap=HashMap<String,String>()
    fun inicAbrev(linhas: List<String>): Boolean {
        abrevMap.clear()
        if (linhas.isEmpty()) return false
        for (raw in linhas) {
            val s=ptrim(raw); if (s=="" || s[0]==';') continue
            val p=ppos("=",s); if (p==0) continue
            val chave=Cp.ansiUpper(ptrim(pcopy(s,1,p-1)))
            if (!abrevMap.containsKey(chave)) abrevMap[chave]=ptrim(pcopy(s,p+1,999))
        }
        return true
    }
    fun buscaAbreviatura(palavra: String): String = abrevMap[Cp.ansiUpper(palavra)] ?: ""

    private var posConector=false
    private fun convmil(s: String): String {
        var conv=""
        if (s=="000") return conv
        if (s=="100") { conv=tabCentena[0]; return conv }
        if (s[0]!='0') { conv=tabCentena[s[0].code-'0'.code]; if (pcopy(s,2,2)=="00") return conv; conv+=E; posConector=true }
        if (s[1]=='1') { conv+=tabDez[s[2].code-'0'.code]; return conv }
        if (s[1]!='0') { conv+=tabDezena[s[1].code-'0'.code]; if (pcopy(s,3,1)=="0") return conv; conv+=E; posConector=true }
        if (s[2]>'0') conv+=tabUnid[s[2].code-'0'.code]
        return conv
    }
    private fun conv3(s: String, i: Int): String {
        val tresdig=pcopy(s,1+i*3,3); var conv=convmil(tresdig)
        if (tabMil[i]!="") if (tresdig!="000") conv += if (tresdig=="001") " "+tabMil[i] else " "+tabMils[i]
        return conv
    }
    fun numeroParaString(v: Long): String {
        if (v==0L) return tabUnid[0]
        var num="00000000000000"+v.toString()
        num=pcopy(num,num.length-14,15)
        var s=""; var ultMilhar=4; val smils=Array(5){""}
        for (i in 0..4) { smils[i]=conv3(num,i); if (smils[i]!="") ultMilhar=i }
        var conect=""
        for (i in 0..ultMilhar) {
            posConector=false
            s += if (i==ultMilhar && smils[i]!="") conect+smils[i] else smils[i]
            if (smils[i]!="") conect="e "
        }
        if (pcopy(s,1,6)=="um mil" && pcopy(s,1,7)!="um milh") s=pdelete(s,1,3)
        return s
    }
    private val ord1=arrayOf("","primeiro","segundo","terceiro","quarto","quinto","sexto","sétimo","oitavo","nono")
    private val ord10=arrayOf("","décimo","vigésimo","trigésimo","quadragésimo","quinquagésimo","sexagésimo","septuagésimo ","octagésimo","nonagésimo")
    private val ord100=arrayOf("","centésimo","ducentésimo","tricentésimo","quadrigentésimo","quingentésimo","seiscentésimo","septigentésimo","octigentésimo","nongentésimo")
    private const val MILESIMO="milésimo"
    fun ordinal(nIn: Long, genero: Char): String {
        var n=nIn
        fun fem(sIn: String): String { var s=sIn; if (genero=='f') { s=s.substring(0,s.length-1)+"a" }; return s }
        if (n>=2000) return ""+numeroParaString(n)
        if (n==0L) return "zero"
        var trad=""
        var v=(n%10).toInt(); n/=10; if (v>0) trad=fem(ord1[v])+" "+trad
        v=(n%10).toInt(); n/=10; if (v>0) trad=fem(ord10[v])+" "+trad
        v=(n%10).toInt(); n/=10; if (v>0) trad=fem(ord100[v])+" "+trad
        v=(n%10).toInt(); if (v>0) trad=fem(MILESIMO)+" "+trad
        return ptrim(trad)
    }
    /**
     * Comprimento, a partir de [ini], de uma sequencia de digitos agrupada por pontos
     * de milhar: um a tres digitos seguidos de um ou mais grupos de exatamente tres.
     * Devolve zero quando nao ha' agrupamento.
     *
     * A sequencia so' e' aceita se o que vem logo depois nao reabrir a numeracao. Essa
     * ressalva e' o que separa um numero de um endereco de rede: em "1.000.000" os dois
     * pontos sao separadores de milhar, mas em "192.168.0.1" o trecho "192.168" e'
     * seguido de ".0", que nao forma grupo de tres, e entao nenhum ponto e' separador.
     */
    private fun corridaAgrupada(texto: String, ini: Int): Int {
        var p = ini
        var d = 0
        while (d < 3 && (pch(texto, p) in '0'..'9')) { p++; d++ }
        if (d == 0) return 0
        if (pch(texto, p) in '0'..'9') return 0          // primeiro grupo com mais de tres
        var grupos = 0
        while (pch(texto, p) == '.' &&
               (pch(texto, p + 1) in '0'..'9') &&
               (pch(texto, p + 2) in '0'..'9') &&
               (pch(texto, p + 3) in '0'..'9') &&
               !(pch(texto, p + 4) in '0'..'9')) {
            p += 4; grupos++
        }
        if (grupos == 0) return 0
        if (pch(texto, p) == '.' && (pch(texto, p + 1) in '0'..'9')) return 0
        return p - ini
    }

    fun numeroParaTexto(texto: String, iRef: IntArray): String {
        var i=iRef[0]; var saida=""
        var soletra=false; var j=i
        while (j<=texto.length) { if (pch(texto,j)=='-') soletra=true else if (!(pch(texto,j) in '0'..'9')) break; j++ }
        if (soletra) {
            while (i<j) { if (pch(texto,i)=='-') saida+=" "+TRACO else saida+=" "+tabUnid[pch(texto,i).code-'0'.code]; i++ }
            iRef[0]=i; return saida
        }
        var n=0L; var inicio=""
        while (i<texto.length && pch(texto,i)=='0' && (pch(texto,i+1) in '0'..'9')) { inicio+=tabUnid[0]+" "; i++ }
        val fimGrupo = i + corridaAgrupada(texto, i)
        j=i
        while (j<=texto.length) {
            val cj=pch(texto,j)
            if (cj in '0'..'9') { if (n<1000000000000000L) n=n*10+(cj.code-'0'.code) else break }
            else if (cj=='.' && j < fimGrupo) { j++; continue }
            else break
            i=j+1; j++
        }
        // rótulo: goto numeral quando fim ou espaço
        if (!(i>texto.length || pch(texto,i)==' ')) {
            if (pch(texto,i)=='º') { iRef[0]=i+1; return ordinal(n,'m') }
            if (pch(texto,i)=='ª') { iRef[0]=i+1; return ordinal(n,'f') }
            if (pcopy(texto,i,2)=="o.") { iRef[0]=i+2; return ordinal(n,'m') }
            if (pcopy(texto,i,2)=="a.") { iRef[0]=i+2; return ordinal(n,'f') }
            if (pcopy(texto,i,3)=="os.") { iRef[0]=i+3; return ordinal(n,'m')+"s" }
            if (pcopy(texto,i,3)=="as.") { iRef[0]=i+3; return ordinal(n,'f')+"s" }
        }
        iRef[0]=i; return inicio+numeroParaString(n)
    }

    private val nomesLetras=arrayOf(
        "espaço","exclamação","aspas","sustenido","cifrão","porcento","é comercial","apóstrofo","abre parênteses","fecha parênteses",
        "asterisco","mais","vírgula","traço","ponto","barra",
        "zéro","um","dois","três","quatro","cinco","seis","séte","oito","nóve",
        "dois pontos","ponto e vírgula","menor que","igual","maior que","interrogação","arrôba",
        "a","bê"," sê"," dê","é","éfe","jê","agá","i","jóta","cá","éle","ême","êne","ó","pê","quê","érre","ésse","tê","u","vê","dábliu","xis","ípsilon","zê",
        "abre colchete","raiz","fecha colchete","circunflexo","sublinhado","crase",
        "a","bê"," sê"," dê","é","éfe","jê","agá","i","jóta","cá","éle","ême","êne","ó","pê","quê","érre","ésse","tê","u","vê","dábliu","xis","ípsilon","zê",
        "abre chave","barra vertical","fecha chave","til")
    private val nomesAcentuadas=arrayOf(
        "A grave","A agudo","A circunflexo","A com til","A com trema","A bola","A É","Cê cedilha","É grave","É agudo","É circunflexo","É com trema",
        "I grave","I agudo","I circunflexo","I com trema","Dê cortado","N com til","Ó grave","Ó agudo","Ó circunflexo","Ó com til","Ó tremado","vezes",
        "Ó cortado","U grave","U agudo","U circunflexo","U com trema")
    private val nomesEspeciais=arrayOf(
        "exclamação reversa","centavos de dólar","libras","símbolo de moeda","iene","barra interrompida","parágrafo","trema","copyright","ordinal feminino",
        "Aspas esquerdas","negação","hífen","Marca registrada","mácron","grau","mais ou menos","elevado ao quadrado","elevado ao cubo","acento agudo",
        "mi","pi","ponto no meio","cedilha","expoente um","ordinal masculino","aspas direitas","um quarto","um meio","três quartos","interrogação reversa")
    fun soletragem(c: Char): String {
        val n=c.code and 0xFF
        return when {
            n in 0x20..0x7E -> nomesLetras[n-0x20]
            n in 0xC0..0xDC -> nomesAcentuadas[n-0xC0]
            n in 0xA1..0xBF -> nomesEspeciais[n-0xA1]
            n > 0xE0 -> soletragem((n-32).toChar())
            else -> ""
        }
    }

    fun preProcessa(textoIn: String): String {
        var texto=textoIn
        if (texto.length==1) texto=soletragem(texto[0])
        var i=1; val textoSai=StringBuilder(textoIn.length + 32)
        fun pegaPalavra(): String {
            val i0=i; var soConsoantes=true
            while (i<=texto.length && S.inA(pch(texto,i))) {
                if (!S.inCons(pch(texto,i))) soConsoantes=false
                i++
                if (i<=texto.length && pch(texto,i)=='-') i++
            }
            var palavra=pcopy(texto,i0,i-i0)
            if (soConsoantes && (pcopy(texto,i,1)!="." || buscaAbreviatura(palavra)=="")) {
                palavra=""
                for (k in i0..i-1) palavra=palavra+" "+soletragem(pch(texto,k))
            }
            return palavra
        }
        while (i<=texto.length) {
            if (pcopy(texto,i-1,3)==" - ") { textoSai.append(','); i++ }
            else if (pch(texto,i)=='-' && texto.length>i && (pch(texto,i+1) in '0'..'9')) { textoSai.append("menos "); i++ }
            else if (pch(texto,i) in '0'..'9') {
                val ir=intArrayOf(i); textoSai.append(' ').append(numeroParaTexto(texto,ir)).append(' '); i=ir[0]
                while (i<=texto.length-1 && (((pch(texto,i)==',' && (pch(texto,i+1) in '0'..'9')) || pch(texto,i)=='.') && (pch(texto,i+1) in '0'..'9'))) {
                    if (pch(texto,i)==',') textoSai.append("vírgula ") else if (pch(texto,i)=='.') textoSai.append("ponto ")
                    i++
                    val ir2=intArrayOf(i); textoSai.append(numeroParaTexto(texto,ir2)).append(' '); i=ir2[0]
                }
            }
            else if (S.inA(pch(texto,i))) {
                val palavra=pegaPalavra()
                if (i>texto.length || pch(texto,i)!='.') textoSai.append(palavra)
                // A abreviatura tambem vale quando o numero vem colado ao ponto,
                // como em "art.5", e nao so' quando seguida de espaco.
                else if (pcopy(texto,i,2)==". " || (pch(texto,i+1) in '0'..'9')) {
                    val abr=buscaAbreviatura(palavra)
                    if (abr=="") textoSai.append(palavra) else { textoSai.append(abr); i++ }
                }
                else textoSai.append(palavra)
            }
            else if (pcopy(texto,i,3)=="...") { textoSai.append("... "); i+=3 }
            else {
                // O ponto so' vira a palavra "ponto" quando liga dois trechos do mesmo
                // tipo: letra com letra, como em enderecos da web, ou digito com digito.
                // Em qualquer outra posicao ele e' um ponto final que ficou grudado no
                // trecho seguinte -- e' o que os aplicativos de mensagens produzem ao
                // colar o horario no fim do texto -- e deve soar como pausa.
                val pAntes = if (i > 1) pch(texto, i-1) else '\u0000'
                val pDepois = pch(texto, i+1)
                val ligaIguais = (S.inA(pAntes) && S.inA(pDepois)) ||
                                 ((pAntes in '0'..'9') && (pDepois in '0'..'9'))
                if (pch(texto,i)=='.' && i<texto.length && ligaIguais)
                    textoSai.append(' ').append(soletragem(pch(texto,i))).append(' ')
                else if (S.pontuacoes.indexOf(pch(texto,i))>=0) textoSai.append(pch(texto,i))
                else { if (!(pch(texto,i)=='\r'||pch(texto,i)=='\n'||pch(texto,i)=='\t')) textoSai.append(' ').append(soletragem(pch(texto,i))).append(' ') }
                i++
            }
        }
        return textoSai.toString()
    }
}

// ============================ PORTUG (tradutor) ============================
object Portug {
    var palavra=""; var pos_i=0; var pos_f=0; var itc=0; var aceito=false
    var rce=""; var rctx=""; var rcd=""
    private fun inCons(c:Char)=S.consoante.indexOf(c)>=0
    private fun inVog(c:Char)=S.vogal.indexOf(c)>=0
    private fun inSet(c:Char,set:String)=set.indexOf(c)>=0

    private fun ctxMain():Boolean {
        aceito=true; var j=1
        while (aceito && j<=rctx.length) {
            if ((pos_i+j-1)>pos_f || rctx[j-1]!=Cp.upcase(pch(palavra,pos_i+j-1))) aceito=false else j++
        }
        return aceito
    }
    private fun ctxEsq():Boolean {
        aceito=true; itc=pos_i-1; var j=rce.length
        while (aceito && j>0) {
            when (rce[j-1]) {
                '%' -> { if (itc!=0 && itc<=pos_f) aceito=false }
                '#' -> { if (itc!=0 && itc<=pos_f) { if (!inVog(pch(palavra,itc))) aceito=false else itc-- } else aceito=false }
                ']' -> { if (itc==0||itc>pos_f||!inSet(pch(palavra,itc),S.AO)) aceito=false else itc++ }
                '_' -> { if (itc!=0) { if (inVog(pch(palavra,itc))) itc-- else aceito=false } }
                '|' -> { if (itc!=0 && inSet(pch(palavra,itc),S.NRS)) itc-- else aceito=false }
                else -> { if (itc!=0 && rce[j-1]==Cp.upcase(pch(palavra,itc))) itc-- else aceito=false }
            }
            j--
        }
        return aceito
    }
    private fun ctxDir():Boolean {
        aceito=true; itc=pos_i+rctx.length; var j=1
        while (aceito && j<=rcd.length) {
            when (rcd[j-1]) {
                '[' -> { if (itc<=pos_f && ((!inCons(pch(palavra,itc)))||inSet(pch(palavra,itc),S.H))) aceito=false }
                '*' -> { if (itc==0||itc>pos_f) aceito=false else if ((!inCons(pch(palavra,itc)))||inSet(pch(palavra,itc),S.RL)) aceito=false }
                '+' -> { if (itc==0||itc>pos_f||!inSet(pch(palavra,itc),S.EI)) aceito=false else itc++ }
                '%' -> { if (itc!=0 && itc<=pos_f) aceito=false }
                '#' -> { if (itc!=0 && itc<=pos_f) { if (!inVog(pch(palavra,itc))) aceito=false else itc++ } else aceito=false }
                '\\' -> { if (itc<=pos_f) { if (inSet(pch(palavra,itc),S.Sset)) itc++ } }
                '&' -> { if (itc<=pos_f) { if (!inSet(pch(palavra,itc),S.LMNRZ)) aceito=false else itc++ } else aceito=false }
                else -> { if (itc<pos_f+1 && rcd[j-1]==Cp.upcase(pch(palavra,itc))) itc++ else aceito=false }
            }
            j++
        }
        return aceito
    }
    fun traduz(pal:String, tonicaIn:Int, fonemas:ArrayList<String>) {
        palavra=pal; pos_i=1; pos_f=palavra.length; val f=StringBuilder(16); var tonica=tonicaIn
        if (tonica<1) tonica=9999
        while (pos_i<=pos_f) {
            val indRegra=pch(palavra,pos_i)
            val list = if (indRegra.code in 0x20..0xFF) Inic.regras[indRegra.code and 0xFF] else null
            var chosen: Regra?=null
            if (list!=null) {
                var k=0
                while (k<list.size) {
                    val r=list[k]; rce=r.ce; rctx=r.ctx; rcd=r.cd
                    if (ctxMain() && ctxEsq() && ctxDir()) { chosen=r; break }
                    k++
                }
            }
            if (chosen!=null) {
                val seq=chosen.fon
                for (jj in 1..seq.length) {
                    if (pos_i>=tonica) { f.append('>'); tonica=255 }
                    if (seq[jj-1]=='&') { fonemas.add(f.toString()); f.setLength(0) } else f.append(seq[jj-1])
                }
                if (seq!="") { fonemas.add(f.toString()); f.setLength(0) }
                pos_i+=chosen.ctx.length
            } else pos_i+=1
        }
        fonemas.add(f.toString())
    }
    private fun pausaPontuacao(c:Char, fonemas:ArrayList<String>) {
        when (c) { ','->fonemas.add("_,"); ':'->fonemas.add("_:"); ';'->fonemas.add("_;"); '.'->fonemas.add("_.")
            '('->fonemas.add("_("); ')'->fonemas.add("_)"); '!'->fonemas.add("_!"); '?'->fonemas.add("_?") }
    }
    private fun destonifica(p:String):Boolean =
        (p.length<3) || p=="POR" || p=="DAS" || p=="DOS" || p=="COM" || p=="N\u00C3O" || p=="SIM"
    private fun coarticula(fonemas:ArrayList<String>) {
        var i=3
        while (i<fonemas.size-1) {
            var s=fonemas[i]
            if (s!="" && s[0]==';') {
                i++; s=fonemas[i]
                if (s!="" && (s[0]=='\u00A8'||s[0]=='>')) s=pdelete(s,1,1)
                if (s!="" && "aeiouwy".indexOf(s[0])>=0) {
                    val s2=fonemas[i-3]
                    if (s2=="r2") fonemas[i-3]="r" else if (s2=="s2") fonemas[i-3]="z"
                }
            }
            i++
        }
    }
    /**
     * [finaliza] indica se este e' o ultimo trecho da linha. Quando falso, a pausa
     * final nao e' acrescentada, porque ela ja' vem do proprio marcador de pausa em
     * que o corte foi feito. Isso permite sintetizar a linha em trechos sem alterar
     * em nada o fluxo de comandos resultante.
     */
    fun compilaFonemas(textoMarcado:List<String>, finaliza:Boolean = true):ArrayList<String> {
        val fonemas=ArrayList<String>(textoMarcado.size*8+4)
        for (posTexto in textoMarcado.indices) {
            fonemas.add(";"+textoMarcado[posTexto])
            var p=Cp.ansiUpper(pcopy(textoMarcado[posTexto],5,999))
            if (p=="") { fonemas.add("__"); fonemas.add(""); continue }
            if (S.delimitadores.indexOf(p[0])>=0) pausaPontuacao(p[0],fonemas)
            else { p=Exc.trata(p); val tonica=if (destonifica(p)) 0 else Tonica.descobre(p); traduz(p,tonica,fonemas) }
        }
        if (finaliza) fonemas.add("__")
        coarticula(fonemas)
        return fonemas
    }
    fun inicTradutor(nrl:List<String>, exc:List<String>):Boolean { val ok=Inic.init(nrl); return if (ok) Exc.carrega(exc) else false }
}

fun pStrToIntOr(s:String, def:Int):Int = try { s.trim().toInt() } catch(e:Exception){ def }

// ============================ PROSODIA ============================
object Prosodia {
    var maxFon=0; val durDif=Array(101){""}; val durVal=IntArray(101)
    // Espelho das duracoes: evita a varredura linear que ocorria uma vez por fonema.
    private val durMap=HashMap<String,Int>(256)
    var maxChaves=0; val chvPal=Array(1001){""}; val chvFun=Array(1001){""}
    var maxProsodia=0
    val prAnt=Array(301){""}; val prAtual=Array(301){""}; val prProx=Array(301){""}; val prCod=Array(301){""}
    var hertz=230; val tabHertz=IntArray(10)
    var listaDif=ArrayList<String>()
    var ultDif="_"; var difAtual=""

    private fun inDif(c:Char)= (c in 'A'..'Z')||c=='2'||c=='@'||c=='_'
    private fun findSection(lines:List<String>, header:String):Int { for (i in lines.indices) if (ptrim(lines[i])==header) return i+1; return -1 }

    fun buscaChave(qualIn:String):String {
        val qual=Cp.ansiUpper(qualIn); var ini=1; var fim=maxChaves; var res=""
        while (ini<=fim) { val meio=(ini+fim)/2
            if (chvPal[meio]==qual) { res=chvFun[meio]; ini=fim+1 }
            else if (chvPal[meio]>qual) fim=meio-1 else ini=meio+1 }
        return res
    }
    private fun ordenaChaves() {
        // ATENCAO: esta ordenacao por trocas NAO e' estavel, e o arquivo portug.pro
        // contem chaves repetidas com valores distintos (por exemplo "por", que
        // aparece como "qu" e como "fu"). Qual delas prevalece depende exatamente
        // desta sequencia de trocas. Substitui-la por uma ordenacao estavel muda a
        // entoacao de algumas palavras. Mantida como no original, de proposito.
        // O custo e' irrelevante: executa uma unica vez, sobre cerca de cem chaves.
        for (i in 1..maxChaves-1) for (j in i+1..maxChaves)
            if (chvPal[i]>chvPal[j]) { val tp=chvPal[i]; chvPal[i]=chvPal[j]; chvPal[j]=tp; val tf=chvFun[i]; chvFun[i]=chvFun[j]; chvFun[j]=tf }
    }
    fun inicProsodia(lines:List<String>):Boolean {
        maxFon=0; maxChaves=0; maxProsodia=0; hertz=230; durMap.clear()
        if (lines.isEmpty()) return false
        var idx=findSection(lines,"[DURA\u00C7\u00C3O]"); if (idx<0) return false
        var i=idx
        while (i<lines.size) { val s=lines[i]; i++
            if (s=="" || s[0]=='*' || s[0]==';') continue
            if (s[0]=='[') break
            val p=ppos("=",s); if (p==0) return false
            maxFon++; durDif[maxFon]=ptrim(pcopy(s,1,p-1)); durVal[maxFon]=pStrToIntOr(ptrim(pcopy(s,p+1,999)),100)
            if (!durMap.containsKey(durDif[maxFon])) durMap[durDif[maxFon]]=durVal[maxFon]
        }
        idx=findSection(lines,"[CHAVES]"); if (idx<0) return false
        i=idx
        while (i<lines.size) { val s=lines[i]; i++
            if (s=="" || s[0]==';' || s[0]=='*') continue
            if (s[0]=='[') break
            val p=ppos("=",s); if (p==0) return false
            maxChaves++; chvPal[maxChaves]=Cp.ansiUpper(ptrim(pcopy(s,1,p-1))); chvFun[maxChaves]=Cp.ansiUpper(ptrim(pcopy(s,p+1,999)))
        }
        ordenaChaves()
        idx=findSection(lines,"[PROS\u00D3DIA]"); if (idx<0) return false
        i=idx
        while (i<lines.size) { var s=lines[i]; i++
            if (s=="" || s[0]==';' || s[0]=='*') continue
            if (s[0]=='[') break
            s=Cp.ansiUpper(s)
            if (pcopy(s,1,6)=="HERTZ=") { s=ptrim(pdelete(s,1,6)); hertz=s.trim().toInt(); continue }
            if (pcopy(s,1,9)=="TABHERTZ=") { s=pdelete(s,1,9)+","; for (c in 0..9) { val p=ppos(",",s); tabHertz[c]=ptrim(pcopy(s,1,p-1)).trim().toInt(); s=pdelete(s,1,p) }; continue }
            val p=ppos("=",s); if (p==0) return false
            maxProsodia++
            val codif=ptrim(pcopy(s,p+1,999)); var seq=ptrim(pcopy(s,1,p-1))+"|||"
            var pp=ppos("|",seq); prAnt[maxProsodia]=pcopy(seq,1,pp-1); seq=pdelete(seq,1,pp)
            pp=ppos("|",seq); prAtual[maxProsodia]=pcopy(seq,1,pp-1); seq=pdelete(seq,1,pp)
            pp=ppos("|",seq); prProx[maxProsodia]=pcopy(seq,1,pp-1)
            prCod[maxProsodia]=codif
        }
        return true
    }
    fun inicListaDifones(linhas:List<String>):Boolean {
        if (linhas.isEmpty()) return false
        val raw=linhas.toMutableList()
        for (i in raw.indices.reversed()) {
            val s=ptrim(raw[i])
            if (s=="" || s[0]=='*' || s[0]==';' || s[0]=='!') raw.removeAt(i)
            else {
                var j=1; while (j<=s.length) { if (!inDif(Cp.upcase(s[j-1]))) break; j++ }
                val d1=pcopy(s,1,j-1)
                var k=j+1; while (k<=s.length) { if (inDif(Cp.upcase(s[k-1]))) break; k++ }
                j=k; k=j+1; while (k<=s.length) { if (!inDif(Cp.upcase(s[k-1]))) break; k++ }
                val d2=pcopy(s,j,k-j)
                raw[i]=d1+"-"+d2
            }
        }
        // A comparacao original era feita sempre sobre a forma minuscula; guardar a
        // lista ja' minuscula da' exatamente a mesma ordem e a mesma busca, sem criar
        // uma cadeia nova a cada passo da busca binaria.
        listaDif=ArrayList(raw.size)
        for (r in raw) listaDif.add(r.lowercase())
        listaDif.sort()
        return true
    }
    private fun findDif(key:String):Boolean {
        val k=key.lowercase(); var lo=0; var hi=listaDif.size-1
        while (lo<=hi) { val mid=(lo+hi)/2; val c=listaDif[mid].compareTo(k); if (c==0) return true; if (c<0) lo=mid+1 else hi=mid-1 }
        return false
    }
    private fun buscaDuracao(s:String):Int = durMap[s] ?: 100

    fun preProsodia(texto:String):ArrayList<String> {
        var pt=1; val saida=ArrayList<String>(); saida.add("[--]")
        while (pt<=texto.length) {
            var s=""; var especial=true; var pal:String
            while (pt<=texto.length && pch(texto,pt)==' ') pt++
            if (pt<texto.length && pch(texto,pt)=='.' && pch(texto,pt+1)=='.') { pal=".-"; while (pt<=texto.length && pch(texto,pt)=='.') pt++; especial=true }
            else if (pt<=texto.length && !(S.alfabeto.indexOf(pch(texto,pt))>=0)) { pal=""+pch(texto,pt)+pch(texto,pt); especial=true; pt++ }
            else { while (pt<=texto.length && S.alfabeto.indexOf(pch(texto,pt))>=0) { s+=pch(texto,pt); pt++ }; pal=s; especial=false }
            if (pal=="") break
            var ch:String
            if (especial) { ch=pal; pal=""+ch[0] } else { ch=buscaChave(pal); if (ch=="") ch="XX" }
            saida.add("["+ch+"]"+pal)
            if (pal!="" && ".!?".indexOf(pal[0])>=0) saida.add("[--]")
        }
        return saida
    }
    fun calculaCurvaProsodia(palavrasComCodigos:List<String>, comProsodia:Boolean):ArrayList<String> {
        var s0=""; var s=""; var sp=""; var ultValor='5'; val lista=ArrayList<String>()
        val ult=palavrasComCodigos.size-1
        for (i in 0..ult+1) {
            if (i<=ult && palavrasComCodigos[i]=="") continue
            s0=s; s=sp; sp = if (i>ult) "" else palavrasComCodigos[i]
            if (s=="") continue
            val cAnt=pcopy(s0,2,2); val cAtual=pcopy(s,2,2); val cProx=pcopy(sp,2,2)
            var cod=""
            if (comProsodia) for (pr in 1..maxProsodia)
                if ((prAnt[pr]==""||prAnt[pr]==cAnt) && (prAtual[pr]==""||prAtual[pr]==cAtual) && (prProx[pr]==""||prProx[pr]==cProx)) { cod=prCod[pr]; break }
            if (cod=="") cod="555" else if (cod[0]=='?') cod=ultValor+cod.substring(1)
            ultValor=cod[2]
            lista.add(cod+"|"+pcopy(s,5,999))
        }
        return lista
    }
    private fun calculaProsodia(estadoIn:Int, cod:String, ultimaLetra:Boolean, percPitch:Double):Pair<String,Int> {
        var estado=estadoIn; var h=0; var posic=0
        when (estado) {
            0 -> { h=tabHertz[cod[0].code-'0'.code]; posic=50; estado=1 }
            2 -> { h=tabHertz[cod[1].code-'0'.code]; posic=80; estado=3 }
            3 -> if (ultimaLetra) { h=tabHertz[cod[2].code-'0'.code]; posic=50 }
        }
        var res=""
        if (h!=0) { val pitch=((percPitch*h*hertz).toInt())/100; res=posic.toString()+" "+pitch.toString() }
        return Pair(res,estado)
    }
    private fun checaDifones(cmd:ArrayList<String>, s:String) {
        if (difAtual!="") {
            if (!findDif(ultDif+"-"+difAtual)) {
                if (ultDif=="r2" && findDif(ultDif+"-_")) cmd.add("_ 50")
                else if (findDif(ultDif+"-y")) cmd.add("y 50")
                else cmd.add("_ 50")
            }
            if (s!="") ultDif=difAtual
        }
    }
    /** Marcador de pausa produzido por preProsodia: codigo de 3 digitos, barra e palavra vazia. */
    fun ehPausa(elem:String):Boolean = elem.length==4 && elem[3]=='|'

    fun aplicaProsodia(fonemas:List<String>, percDur:Double, percPitch:Double):ArrayList<String> {
        val cmd=ArrayList<String>(fonemas.size+8)
        var amplif=100; var cod="555"; var estado=0; var tamanho=0; ultDif="_"; difAtual=""; var duracao=0
        for (i in fonemas.indices) {
            var prosodia=""; var s=fonemas[i]
            val ultimaLetra=(i==fonemas.size-1) || (fonemas[i+1]=="")
            var guard=false
            if (s=="") { amplif=100; difAtual=s; guard=true }
            if (!guard && pcopy(s,1,1)==";" && pcopy(s,5,1)=="|") { cod=pcopy(s,2,3); s=pdelete(s,2,4); tamanho=s.length; estado=0; guard=true }
            if (!guard) {
                if (s[0]=='>') { amplif=145; s=pdelete(s,1,1); if (s!="" && s[0]=='\u00A8') s=pdelete(s,1,1); estado=2 }
                else if (s[0]=='\u00A8') { s=pdelete(s,1,1); amplif=100 }
                if (s[0]=='_') { if (s.length==1) s="_ 100"; duracao = if (s[1]==' ') ptrim(pcopy(s,3,999)).trim().toInt() else buscaDuracao(s); s="_" }
                else { duracao=buscaDuracao(s); if (estado<2) { if (tamanho>13) duracao=duracao*80/100 else if (tamanho>9) duracao=duracao*90/100 } }
                difAtual=s
                duracao=((duracao.toDouble()*amplif*percDur).toInt())/100
                s=difAtual+" "+duracao.toString()
                val pr=calculaProsodia(estado,cod,ultimaLetra,percPitch); prosodia=pr.first; estado=pr.second
                if (prosodia!="") s=s+" "+prosodia
            }
            checaDifones(cmd,s)
            cmd.add(s)
        }
        return cmd
    }
}

