# Novidades

Notas de cada versão, escritas para quem usa o app. A seção de uma versão vira o texto da página de Releases
quando a tag é publicada (ver [docs/RELEASE.md](docs/RELEASE.md)). Formato: `## vX.Y.Z — AAAA-MM-DD`.

## v0.5.0 — 2026-11-22

### Novo
- **Galeria de gravações** (Ajustes › Gravações › Ver gravações, ou tocando na miniatura da última gravação):
  assista, compartilhe, renomeie e apague suas gravações e replays sem sair do app.
  A miniatura da última gravação agora continua lá depois de fechar o app.
- **Narração pelo microfone** (Ajustes › Narração): comente enquanto grava. Sua voz entra só no arquivo (gravação e replay),
  nunca no alto-falante, e cada fonte tem seu volume. Use fone de ouvido para evitar eco.
  Por privacidade, a narração começa sempre desligada e um ícone de microfone aparece enquanto ele está aberto.
- **Qualidade da gravação**: Econômica, Padrão ou Alta. Em aparelhos compatíveis, a opção **Arquivos menores (H.265)**
  grava com cerca de 40% menos espaço (alguns players antigos não abrem esse formato).
- **Timer de gravação**: 15 min, 30 min, 1 h ou 2 h. A gravação para e salva sozinha, mesmo na janela flutuante.

### Corrigido
- A "última gravação" podia mostrar um replay salvo no meio da gravação em vez da gravação.
- Avisos e indicadores se sobrepunham em celulares estreitos.

## v0.4.0 — 2026-11-15

### Novo
- **Replay instantâneo** (Ajustes › Gravações): guarda os últimos 30 s, 1 min ou 2 min. Aconteceu algo épico?
  Toque em **Salvar replay** e o trecho vai para Filmes/ScreenMirror. Vem desligado porque gasta mais bateria.
  As durações que não cabem na memória na qualidade atual aparecem desabilitadas.
- **Janela flutuante**: ao sair do app com a placa ligada, a imagem continua numa janelinha por cima dos outros apps,
  com som e gravação. Na janela há os botões Silenciar e Salvar replay.
- **Gestos**: deslize para cima ou para baixo na metade esquerda para o brilho, na direita para o volume.
  Dois toques alternam entre Ajustar e Preencher. Valem só sem zoom e com o toque destravado.
- **Silenciar** no canto superior direito: corta o som do aparelho na hora, sem tirar o som da gravação.

### Corrigido
- Em celulares deitados com o painel aberto, os botões ficavam apertados ou encostados.
- Textos cortados na barra de controles da TV com fonte grande.

## v0.3.0 — 2026-11-14

### Novo
- **Ícone novo**: conector HDMI com o ponto verde de "ao vivo", sobre fundo violeta. A TV ganhou banner novo também.
- **Girar e espelhar a imagem** (Ajustes › Tamanho da imagem): girar 180°, espelhar na horizontal ou na vertical.
  Corrige câmeras montadas de ponta-cabeça, e o vídeo gravado sai do mesmo jeito.
- **Zoom com pinça** (de 1× a 4×), arrastando para mover. Dois toques voltam ao normal. Só muda a tela; a gravação não é afetada.
- **Guias de enquadramento**: terços, grade ou área segura, desenhadas por cima da imagem (não aparecem na gravação).
- **Travar o toque**: o cadeado no canto bloqueia toques acidentais enquanto você joga. Segure 2 s no cadeado para destravar.
- **Atraso do som** (Ajustes › Som): de 0 a 300 ms, para alinhar o som com a imagem. A gravação continua sem atraso.
- **Sobre a placa** (Ajustes): mostra as resoluções, formatos e o som que sua placa oferece, com o botão
  **Copiar relatório** para mandar ao suporte.

### Corrigido
- O zoom saía das bordas da imagem quando o aparelho girava.
- Textos cortados nos botões de girar e espelhar e sobreposição do zoom com a barra de status em celulares estreitos.
- Mais proteção contra placas que enviam nomes com caracteres estranhos.

## v0.2.0 — 2026-11-13

### Novo
- **Visual novo** em todo o app, com foco em deixar o vídeo em primeiro plano.
- **Boas-vindas** na primeira abertura, explicando o encaixe e por que o Android pede "câmera".
- **Predefinições de qualidade**: Menor atraso, Equilibrado e Melhor qualidade, calculadas a partir da sua placa.
  Resolução e taxa de quadros manuais ficam em "Avançado".
- **Saúde do sinal** na barra de status (barras verdes, amarelas ou vermelhas) e mini medidor de som.
- **Tempo restante de gravação** junto do cronômetro, e atalho para **abrir a última gravação**.
- Tela inicial mostra o que já está conectado: console, placa, adaptador e aparelho.
- Barra de controles própria para **TV**, com letras maiores e navegação pelo controle remoto.

### Corrigido
- Tocar numa predefinição logo depois de começar a gravar podia trocar a resolução no meio do arquivo.
- Um erro de gravação podia sumir sem ser visto ao voltar para o app.
- "0 GB livres" aparecia mesmo com espaço suficiente.

## v0.1.6 e anteriores — 2026-11-12 a 2026-11-13
- Primeiras versões: imagem da placa em tela cheia, escolha de resolução, taxa de quadros e tamanho da imagem, som da placa,
  gravação em MP4 na pasta Filmes/ScreenMirror.
- Som direto pela USB quando o Android não reconhece o áudio da placa.
- Vídeo "sem compressão" para placas que só oferecem certos modos assim.
- Correção do "Sinal perdido" logo ao conectar e da taxa de quadros que não era aplicada.
