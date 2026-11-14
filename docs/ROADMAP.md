# Roadmap

> Dono: **PO**. Lista de recursos aprovados pelo usuário em 2026-11-14 e a ordem em que entram.
> Cada ciclo (`/cycle`) pega a próxima versão daqui. Quando um item é concluído, ele passa para "Feito" no STATUS.md e sai desta lista.
> Esforço: **P** = cabe com folga num ciclo · **M** = um ciclo inteiro · **G** = mais de um ciclo ou depende de algo novo.
> Públicos: 🎮 gamer · 🎥 criador de conteúdo · 🔧 maker.

> v0.3 entregue em 2026-11-14 (ícone v2, I-01, I-02, I-04, I-07, I-12, I-20): ver STATUS.md › Feito.

## v0.4: diferenciais (próximo ciclo)
| ID | Recurso | Para quem | Esforço | Notas |
|---|---|---|---|---|
| I-15 | Replay instantâneo: salvar os últimos 30 s, 1 min ou 2 min | 🎮 | M | Buffer circular do vídeo já codificado, com teto de memória (`ponytail:` com o limite). Exige o encoder ligado em segundo plano: medir bateria e calor. |
| I-09 | Janela flutuante (picture-in-picture) | 🎮🔧 | M | Vídeo e som continuam. Controles escondidos. Interage com RN-12 e B-09. |
| I-14 | Botão rápido de silenciar no overlay | 🎮 | P | — |
| I-08 | Gestos: deslizar na vertical para volume e brilho, toque duplo para alternar o tamanho da imagem | 🎮 | P | Não pode conflitar com I-02 (zoom). |

## v0.5: criadores
| ID | Recurso | Para quem | Esforço | Notas |
|---|---|---|---|---|
| I-13 | Narração pelo microfone do celular, misturada na gravação | 🎥 | M | Permissão de microfone continua opcional. Volume de cada fonte separado. |
| I-17 | Galeria interna: listar, assistir, renomear, compartilhar e apagar | 🎥🎮 | M | Absorve B-24 (última gravação entre sessões). Só MediaStore, sem permissão de armazenamento. |
| I-16 | Qualidade da gravação (bitrate baixo, médio ou alto) e H.265 | 🎥 | P | H.265 só se o encoder do aparelho suportar. Atualiza a estimativa de tempo restante. |
| I-18 | Timer de gravação: parar sozinho após X min | 🔧 | P | — |

## Conforto e compatibilidade (encaixar onde couber)
| ID | Recurso | Para quem | Esforço | Notas |
|---|---|---|---|---|
| I-03 | Brilho, contraste e saturação | 🎮🎥 | P | ColorMatrix no `Paint` do render. Só na tela. |
| I-06 | Painel de diagnóstico: fps reais, quadros perdidos, formato, banda USB | 🔧 | P | Junto com I-20 se sobrar espaço. |
| I-10 | Ajustes salvos por placa (VID:PID) | 🔧 | P | Hoje os ajustes são globais (SharedPreferences `settings`). |
| I-11 | Aviso de bateria e aquecimento, com sugestão de baixar o fps | 🎮 | P | `PowerManager.getThermalHeadroom`/`OnThermalStatusChangedListener` (API 29). |
| I-21 | Mais formatos: NV12 e H.264 | todos | M–G | = B-21 + decoders. Prioridade definida pelos relatórios da I-20. |

## Depois, se houver demanda
| ID | Recurso | Para quem | Esforço | Notas |
|---|---|---|---|---|
| I-05 | Zebra, *focus peaking* e histograma | 🎥 | G | Exige processar cada quadro na GPU (AGSL é API 33+, então avaliar). Novo ADR. |
| I-19 | Câmera frontal na gravação (facecam) | 🎥 | G | Compete com a placa por banda e CPU. Fazer prova de conceito antes. |

## Bloqueado por decisão do usuário
| ID | Recurso | Bloqueio |
|---|---|---|
| I-22 | Transmissão ao vivo (Twitch/YouTube, RTMP) | **U-05**: exige internet e login, o que quebra o princípio "nada sai do aparelho". |
