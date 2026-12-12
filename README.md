# Voz Liane, para Android

A voz Liane, a voz br4 do projeto MBROLA, como mecanismo de voz do Android. Funciona
com o TalkBack e com qualquer aplicativo que use a voz do sistema.

Este é um projeto independente, sem vínculo com o Serpro, o NCE/UFRJ ou o projeto
MBROLA.

## Instalar

Baixe o instalador na seção Releases
(<https://github.com/lucasantoniocwb/vozliane-android/releases>). Requer Android 7.0 ou
mais novo.

Depois de instalar, escolha "Voz Liane" como mecanismo preferido nas configurações de
voz do Android. O aplicativo "Voz Liane" abre a tela de ajustes.

## Como funciona

- Fala qualquer texto com as regras de português do LianeTTS, para qualquer idioma
  pedido pelo Android.
- A voz vai dentro do aplicativo. Funciona sem internet e antes do primeiro
  desbloqueio do celular.
- Lê datas, horas, valores em reais, porcentagens, números com milhar, CEP, CPF, CNPJ,
  telefones, unidades de medida e endereços de internet.
- Emojis e símbolos são lidos pelo nome em português.

## Ajustes

Na tela de ajustes, regule a velocidade, o tom e o volume, e ouça o resultado. Duas
caixas decidem se valem a velocidade e o tom escolhidos ali ou os que cada aplicativo
pedir.

## Pastas

- `app/src/main/kotlin`: o aplicativo e o tradutor de português.
- `app/src/main/cpp`: a ponte com o MBROLA e, em `mbrola/`, o código do MBROLA.
- `app/src/main/assets`: a voz br4, as tabelas do tradutor e os textos das licenças.

## Compilar

Precisa do JDK 17 ou mais novo e do SDK do Android com a plataforma 37.2, as
build-tools 37.0.0, o NDK 30.0.16248370 e o CMake 4.1.2. Informe onde está o SDK pela
variável `ANDROID_HOME` ou num arquivo `local.properties` com a linha
`sdk.dir=/caminho/do/sdk`. Depois rode:

    ./gradlew assembleRelease

O instalador sai em `app/build/outputs/apk/release/`.

## Créditos

- A voz br4 foi criada por iniciativa do Serpro (Serviço Federal de Processamento de
  Dados), com gravações de Liane Paixão Borges e consultoria técnica de José Antonio
  Borges. A base de difones br4 é da Faculté Polytechnique de Mons, e a base de
  difones original, do Serpro.
- O tradutor de português foi portado do LianeTTS, do Serpro, de José Antonio Borges e
  Antonio Anibal Teles (NCE/UFRJ), distribuído sob a GNU Lesser General Public
  License. Ele descende do tradutor fonético criado em 1987 por Alexandre Plastino de
  Carvalho, Sylvia de Oliveira e Cruz e Verônica Lourenço de Herval Costa, adaptado
  para o Dosvox. O dicionário de exceções vem do Dosvox (NCE/UFRJ), software livre
  distribuído segundo a licença GPL.
- Os nomes de emojis e símbolos vêm do NVDA, de NV Access e colaboradores, sob a GNU
  General Public License, versão 2 ou posterior, e do Unicode CLDR, sob a Licença
  Unicode, versão 3.
- O sintetizador MBROLA foi criado por Thierry Dutoit e Vincent Pagel, no laboratório
  TCTS da Faculté Polytechnique de Mons. As modificações feitas nele estão em
  `app/src/main/cpp/mbrola/MODIFICACOES.md`.

## Licença

Copyright (C) 2026 Lucas Antonio Ferreira de Oliveira.

O Voz Liane é software livre: você pode redistribuí-lo e modificá-lo nos termos da
GNU Affero General Public License, publicada pela Free Software Foundation, na versão 3
da licença ou, a seu critério, em qualquer versão posterior. O texto completo está no
arquivo `COPYING`.

Este programa é distribuído na esperança de que seja útil, mas SEM NENHUMA GARANTIA,
nem mesmo a garantia implícita de COMERCIABILIDADE ou de ADEQUAÇÃO A UM PROPÓSITO
ESPECÍFICO.

A voz br4 (`app/src/main/assets/br4`) não é software livre e não está sob essa
licença. Ela só pode ser usada com o programa MBROLA e só pode ser distribuída sem
cobrança, acompanhada do seu aviso de licença, que está em
`app/src/main/assets/br4-license.txt`. Por isso o Voz Liane é gratuito, e qualquer
cópia ou versão modificada dele que inclua a br4 também precisa ser.

Os demais componentes de terceiros e as suas licenças estão listados em
`app/src/main/assets/LICENCAS-TERCEIROS.txt`. Os arquivos `gradlew`, `gradlew.bat` e
`gradle/wrapper/` são do Gradle, sob a Apache License, versão 2.0.
