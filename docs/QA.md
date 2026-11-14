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
