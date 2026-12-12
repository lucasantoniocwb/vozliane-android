# MBROLA

Código do sintetizador MBROLA, da Faculté Polytechnique de Mons (laboratório TCTS),
sob a GNU Affero General Public License, versão 3 ou posterior (arquivo `LICENSE`).

Origem: <https://github.com/numediart/MBROLA>, commit
`274dead162f2826dc38c208fba92efeddb724c33`. Estão aqui só as pastas usadas pela
biblioteca: `Database`, `Engine`, `LibOneChannel`, `Misc` e `Parser`.

Arquivos modificados em 2026 por Lucas Antonio Ferreira de Oliveira, para o Voz Liane.
Nenhuma modificação mexe na síntese.

- `Database/database.c` e `Database/database.h`: acrescentado o fluxo opcional
  `mbr_preset_database`. Quando não é nulo, `ReadDatabaseHeader` lê a base de difones
  desse fluxo em vez de abrir o arquivo pelo nome. Com ele a base é lida direto de
  dentro do instalador, sem cópia em disco. Valendo nulo, nada muda.
- `LibOneChannel/onechannel.c`: a definição local de `close_InputFifo`, antes restrita
  ao Visual C++, passa a valer em todos os compiladores, para que a biblioteca compile
  com o clang.
- `Parser/input_fifo.c`: `readline_InputFifo` passa a devolver `long`, o tipo declarado
  em `readline_InputFunction`.
