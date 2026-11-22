# QA — Estratégia e casos de teste

> Dono: **QA**. Cada caso referencia RF/RN de [PRODUCT.md](PRODUCT.md).

## Níveis
1. **Unitário (sem aparelho)** — rodar sempre:
   - `cd native && cargo test` → montagem de quadros UVC, limites de memória, pacotes malformados.
   - `./gradlew :app:testDebugUnitTest` → parser de descritores, escolha de modo (RN-03), alt setting, escala.
2. **Revisão estática** — QA lê o diff contra as regras de negócio (o que um teste unitário não cobre).
3. **Manual em aparelho** — tabela abaixo (registrar resultado em STATUS.md).

## Casos manuais
| ID | Passos | Esperado | Regra |
|---|---|---|---|
| T-01 | Conectar placa com app fechado | Sistema oferece abrir o app; aceitando, vídeo aparece sem novo diálogo | RF-01 |
| T-02 | Abrir app e depois conectar | Pede permissão USB; após aceitar, vídeo aparece | RF-01 |
| T-03 | Abrir lista de resoluções | Só itens dos descritores; MJPEG e YUY2 habilitados (mesma resolução nos dois: MJPEG primeiro, YUY2 como "· sem compressão"); NV12/H.264/frame-based desabilitados | RN-01, RN-02 |
| T-19 | Trocar MJPEG ↔ sem compressão na mesma resolução; gravar em modo sem compressão | Troca aplica; recusa volta ao modo anterior; vídeo gravado com cores corretas | RN-02, RF-06 |
| T-04 | Trocar 1080p→720p | Aplica em ≤2 s, sem crash | RF-02, CA-03 |
| T-05 | Trocar fps | Lista muda conforme resolução; fps medido acompanha | RF-03 |
| T-06 | Alternar 4 modos de tela em retrato e paisagem | Geometria correta, sem distorção em Ajustar/Preencher | RF-04 |
| T-07 | Áudio liga/desliga/volume | Som da fonte no alto-falante; volume independente | RF-05 |
| T-08 | Negar permissão de microfone | Vídeo funciona; áudio toca via USB direto (ADR-006). Só se o USB direto falhar: "sem permissão" | RN-06 |
| T-17 | Áudio via USB direto (MS2109): L/R corretos, sem chiado/velocidade errada; trocar resolução com áudio ligado | Som limpo; troca de modo não falha por banda USB | ADR-006 |
| T-18 | Desplugar/replugar e sair/voltar ao app com áudio USB direto | Áudio volta sem reiniciar o app | RF-05 |
| T-09 | Gravar 1 min com áudio | MP4 em Filmes/ScreenMirror, toca com A/V sincronizado | RF-06, CA-04 |
| T-10 | Tentar trocar resolução gravando | Controles desabilitados com dica | RN-04 |
| T-11 | Desconectar placa gravando | Arquivo salvo e reproduzível | RN-07 |
| T-12 | Reabrir app | Mesma configuração restaurada; se inexistente, maior MJPEG/maior fps | RF-08, RN-03 |
| T-13 | 30 min contínuos 1080p30 | Sem crash/vazamento (memória estável no profiler) | CA-01 |
| T-14 | Girar a tela durante exibição | Stream não reinicia | ADR-004 |
| T-15 | Navegar só com D-pad (TV) | Tudo alcançável com foco visível | CA-05 |
| T-16 | Pouco espaço livre | Gravação não inicia, aviso | RN-08 |
| T-20 | Girar 180° / espelhar ↔ / ↕ e gravar, em MJPEG e em sem compressão (YUY2) | Tela e arquivo com a mesma orientação nos dois formatos; chips travados gravando | I-01 |
| T-21 | Zoom 3× arrastado até a borda, depois girar a tela; pinçar durante a volta a 1× (toque duplo) | Imagem volta para dentro das bordas sem faixa preta; a pinça assume na hora | I-02 |
| T-22 | Zoom em celular retrato com aviso na tela | Pílula de zoom abaixo do status, avisos descem; nada encosta no cadeado | I-02 |
| T-23 | Cada guia (Terços, Grade, Área segura) com zoom e gravando | Linhas acompanham a imagem; arquivo sem guias | I-04 |
| T-24 | Travar toque; tocar/arrastar; segurar o cadeado 2 s; repetir com TalkBack (toque duplo no cadeado) | Toque não chega aos controles; destrava só segurando ou pela ação do TalkBack; teclas/Voltar seguem | I-07 |
| T-25 | Atraso do som 0 → 300 ms com fala na tela; mudar o atraso gravando | Som acompanha a boca; arquivo gravado sem atraso | I-12 |
| T-26 | Sobre a placa: conferir modos/áudio; Copiar relatório e colar; paisagem 800×360 | Lista igual aos descritores; som tocando = suportado; relatório sem caracteres estranhos; lista rola com nome/VID | I-20 |
| T-27 | Replay 30 s, 1 min e 2 min (os que couberem): encher, salvar sem gravar e salvar gravando; salvar 2× seguidas | MP4 em Filmes/ScreenMirror com a duração escolhida (±1 s), som em sincronia, abre na galeria; a gravação em curso não é afetada; o 2º replay pode repetir parte do 1º (buffer não zera); chave e durações travadas gravando | I-15 · RN-13 · BUG-02/04 |
| T-28 | Salvar replay e, durante o "Salvando…": tocar Gravar; desconectar a placa; sair do app (Início) | Gravar fica desabilitado ("aguarde") e não grava nem para; desconectar/sair não trava o app nem deixa arquivo pela metade (ou salva inteiro ou não aparece) | I-15 · RN-07/12 · BUG-03 |
| T-29 | Replay ligado com buffer cheio: trocar resolução/fps (preset e Avançado) | Buffer volta a 0:00 e enche de novo; a duração marcada segue o que cabe no novo modo (RN-13) | I-15 · RN-04/13 |
| T-30 | Janela flutuante (PiP) gravando: Silenciar/Ativar som e Salvar replay pelas ações; girar o aparelho antes de sair; repetir em Android 10 (entrada por Início) | Ponto vermelho pulsando; ícone da ação muda com o estado; replay salvo via Toast; animação de entrada sai da imagem certa depois de girar; Android 10 entra no PiP ao apertar Início | I-09 · RN-14 · BUG-05 |
| T-31 | Gestos: deslizar brilho (esq.) e volume (dir.), toque duplo Ajustar↔Preencher, com zoom 1× e com zoom 2× | Brilho/volume seguem o dedo sem mexer nos controles; com zoom só a pinça/arrasto valem e o toque duplo volta a 1×; nada a partir das bordas de gesto do sistema | I-08 |
| T-32 | Silenciar gravando, depois gravar 30 s; na TV, OK no bloco Som | Alto-falante mudo, arquivo com som; pill mostra silenciado com barras vivas; TV troca o valor para "Silenciado" | I-14 · RN-15 |
| T-33 | Replay ligado (e gravando): tirar o cabo de som/HDMI de áudio ou derrubar o som da placa por ~5 s e voltar; salvar replay e parar a gravação | Som volta sincronizado com o vídeo no replay e na gravação (sem atraso acumulado) | I-15 · RN-06 · BUG-01 |
| T-34 | Timer 15 min gravando: (a) no app; (b) em PiP; (c) com o toque travado. Tentar mudar o timer gravando | Para e salva sozinho no tempo; aviso "Tempo do timer acabou…" no app e Toast em PiP; restante aparece no cronômetro; timer travado gravando; volta a Desligado ao fechar o app | I-18 · RN-16 · BUG-02 |
| T-35 | Qualidade Econômica/Padrão/Alta, 1 min cada, com e sem H.265; modo que o HEVC não aceita (ex.: 4K60) | Tamanhos ~0,5×/1×/1,5× (H.265 ~0,6× do H.264); arquivo HEVC toca na galeria e no player do sistema; sem HEVC de hardware a chave some; modo sem HEVC grava H.264 com a linha amarela; trocar qualidade/H.265 zera o replay | I-16 · RN-17 · BUG-03 |
| T-36 | Galeria: gravar, salvar replay gravando e parar; renomear (vazio, `a/b`, `.x`, nome existente, com e sem `.mp4`); apagar; compartilhar; apagar um vídeo pelo app Arquivos e voltar; Android 10 vs 11+; reinstalar o app e abrir a galeria | Ordem pelo último terminado (a gravação parada depois do replay vem primeiro, e é a miniatura do rodapé); erros de nome em vermelho e Salvar desabilitado; `.mp4` não duplica; apagar some do disco; compartilhar abre o seletor; apagado fora some ao reabrir; arquivos antigos: anotar se aparecem e se pedem confirmação do sistema (Android 10 vs 11+) | I-17 · RN-18 · BUG-04/05 |
| T-37 | Narração: (a) negar a permissão e depois "não perguntar de novo"; (b) só mic (som da placa desligado); (c) placa usando a entrada do sistema (AudioRecord); (d) receber uma ligação no meio da gravação; (e) replay com narração; (f) T-33 com a narração ligada; (g) suspender/tirar a placa e voltar | (a) chave volta a desligada com aviso; depois legenda + "Abrir configurações"; (b) arquivo só com a voz; (c) som da placa continua e a chave fica desabilitada com o motivo, ou os dois juntos; (d) chave desliga com "O microfone parou…" e a UI não fica "ligada"; (e) voz no replay, indicador `Mic` no pill/mini pill/galeria; (f) som da placa e voz em sincronia; (g) volta com a narração desligada e o mic fechado | I-13 · RN-19 · SEC-16 · BUG-01 |

## Matriz de dispositivos mínima
Celular Android 10 baixo custo · celular Android 14+ topo · tablet ≥10" · TV box Android TV.
Placas: MS2109 (USB 2.0, MJPEG) · MS2130 (USB 3.0).

## Template de bug (curto)
```
BUG-xx [severidade: bloqueante|alta|média|baixa] título
Regra: RF/RN-xx · Arquivo: caminho:linha (se estático)
Passos: 1. … 2. …
Esperado: … · Obtido: …
```
Bugs abertos vão para a seção "Bugs" de [STATUS.md](STATUS.md).
