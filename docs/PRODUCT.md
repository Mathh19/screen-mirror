# Produto — Screen Mirror

> Dono: **PO**. Fonte da verdade para regras de negócio. Mudou regra? Atualize aqui e cite o ID no commit.

## Visão
Usar qualquer aparelho Android com tela como **monitor HDMI portátil**: console, câmera, notebook, Raspberry Pi
→ cabo HDMI → placa de captura USB (UVC) → OTG → aparelho. Baixa latência, áudio no próprio aparelho, gravação.

## Personas
- **Gamer/streamer portátil**: quer latência baixa e 60 fps.
- **Técnico/maker**: liga Raspberry/servidor sem monitor; quer "plugar e ver".
- **Criador de conteúdo**: usa câmera via HDMI e grava o que vê.

## Requisitos funcionais
| ID | Requisito |
|---|---|
| RF-01 | Detectar placa de captura UVC ao conectar (abrir o app automaticamente se o usuário permitir). |
| RF-02 | Listar **resoluções** suportadas pela placa e permitir trocar em tempo real. |
| RF-03 | Listar **taxas de quadros** suportadas para a resolução escolhida e permitir trocar. |
| RF-04 | **Tamanho de tela**: modos Ajustar (letterbox), Preencher (corta), Esticar, 1:1 (pixel nativo). |
| RF-05 | **Áudio** da placa reproduzido no aparelho: ligar/desligar e volume próprio. |
| RF-06 | **Gravação** do sinal recebido (vídeo + áudio) em MP4, salvo na galeria (Filmes/ScreenMirror). |
| RF-07 | Tela cheia imersiva; controles aparecem ao tocar e somem sozinhos. |
| RF-08 | Lembrar última configuração (resolução, fps, modo de tela, áudio, volume). |
| RF-09 | Indicadores: resolução/fps ativos, fps real medido, tempo de gravação. |

## Regras de negócio
| ID | Regra |
|---|---|
| RN-01 | Só exibir resoluções/fps que a placa **anuncia** nos descritores; nunca valores inventados. |
| RN-02 | Formatos de vídeo suportados: **MJPEG** e **YUY2** (sem compressão, usado pelas placas em modos de baixa resolução/fps). Outros (NV12/H.264/frame-based) aparecem desabilitados com aviso. Na lista, se a mesma resolução existe em MJPEG e YUY2, o MJPEG vem primeiro. |
| RN-03 | Se a última configuração salva não existir na placa conectada, usar a **maior resolução MJPEG** com o **maior fps** disponível. |
| RN-04 | Trocar resolução/fps **durante gravação** não é permitido: controles ficam desabilitados com dica "pare a gravação". |
| RN-05 | Gravação usa a resolução e fps **da fonte** (não a da tela do aparelho); H.264 + AAC 48 kHz. |
| RN-06 | Áudio desligado ⇒ gravação sem trilha de áudio. O áudio da placa sai no aparelho mesmo sem a permissão de microfone (leitura USB direta, ADR-006); falhando tudo, o vídeo segue funcionando. |
| RN-07 | Desconectar a placa durante gravação ⇒ finalizar e **salvar** o arquivo (nunca perder o que já foi gravado). |
| RN-08 | Pouco espaço (< 500 MB livres) ⇒ não iniciar gravação e avisar. |
| RN-09 | Nenhum dado sai do aparelho: sem internet, sem analytics, sem conta. |
| RN-10 | Uma placa por vez. |
| RN-11 | Tela não apaga enquanto houver sinal. |
| RN-12 | App em segundo plano libera a placa e finaliza a gravação salvando o arquivo (gravação em background = backlog, exige foreground service). |
| RN-13 | Replay instantâneo (I-15) vem **desligado** (mantém o codificador ativo, gasta bateria). Ligado, guarda os últimos 30 s/1 min/2 min; as durações que não cabem no teto de **128 MB** de memória no bitrate do modo atual aparecem desabilitadas. "Salvar replay" gera um MP4 em Filmes/ScreenMirror como uma gravação, funciona também durante uma gravação, e tem as mesmas regras de espaço (RN-08). Trocar resolução/fps zera o buffer. Durante uma gravação, a chave e as durações ficam travadas (como RN-04). Salvar não apaga o buffer. |
| RN-14 | Janela flutuante (I-09): ao sair do app com a placa conectada, ele entra em picture-in-picture. Vídeo, som, gravação e replay continuam; os controles somem. Fechar a janela aplica RN-12. Sem PiP na TV. |
| RN-15 | Gestos (I-08) só valem com zoom 1× e toque destravado. Vertical na metade esquerda = brilho da janela do app; na direita = volume do app. Toque duplo alterna Ajustar ↔ Preencher. "Silenciar" (I-14) só zera a reprodução, sem desligar o som da gravação. |
| RN-16 | Timer de gravação (I-18): Desligado · 15 min · 30 min · 1 h · 2 h. Ao chegar no tempo, a gravação para e salva (mesmo aviso de "Gravação salva"). Escolher o timer fica travado durante a gravação; o tempo restante aparece junto do cronômetro. Não persiste: cada gravação começa com o último valor escolhido na sessão. |
| RN-17 | Qualidade da gravação (I-16): Econômica (0,5× do bitrate atual) · Padrão (1×) · Alta (1,5×), teto de 40 Mbps. "Arquivos menores (H.265)" só aparece se o aparelho tiver codificador HEVC, com aviso de que alguns players antigos não abrem. Com H.265 o bitrate é **0,6×** o do H.264, para qualidade parecida com arquivo menor. Vale para gravação **e replay** (mesmo codificador, ADR-007): trocar zera o replay e recalcula durações e tempo restante. Travado durante a gravação. Persistido. |
| RN-18 | Galeria (I-17): lista só os vídeos do app em Filmes/ScreenMirror (gravações e replays), do mais novo ao mais antigo, sem permissão de armazenamento. Ações: assistir, compartilhar, renomear e apagar (com confirmação). Arquivos de uma instalação anterior podem pedir confirmação do sistema para apagar ou renomear. A "última gravação" passa a vir daqui (resolve B-24). |
| RN-19 | Narração (I-13): microfone do aparelho misturado só no arquivo (gravação e replay), nunca tocado no alto-falante (evita microfonia). Permissão de microfone pedida ao ligar; negada ⇒ narração desligada, resto normal. Volumes separados na mixagem: som da placa e microfone. Ligar/desligar travado durante a gravação; volumes livres. Sugere fone de ouvido. **Não persiste**: cada sessão começa com a narração desligada, porque com o replay ligado o microfone ficaria aberto o tempo todo sem a pessoa lembrar. Se o aparelho não permitir capturar o microfone junto com o som da placa, a opção aparece desabilitada com o motivo. |

## Critérios de aceite (MVP)
- CA-01: Placa MS2109 (ou similar MJPEG) em 1920×1080@30 exibe imagem estável por 30 min sem crash.
- CA-02: Latência percebida (vídeo) ≤ 150 ms em aparelho médio (Snapdragon 7xx ou equivalente).
- CA-03: Troca de resolução aplica em ≤ 2 s.
- CA-04: Arquivo gravado abre na galeria com áudio sincronizado (desvio ≤ 100 ms).
- CA-05: Layout utilizável de 4,7" retrato a tablet 12" paisagem e TV (D-pad).

## Fora de escopo (MVP)
iOS/iPadOS (iPadOS 17+ tem UVC nativo — candidato a v2), YUY2/NV12, captura de screenshot, streaming para rede,
várias placas simultâneas, edição de vídeo.

## Decisões que só o usuário pode tomar (o PO escala aqui)
| # | Pergunta | Status |
|---|---|---|
| U-01 | Nome final do app e ícone | ✅ Nome **Screen Mirror** (usuário). Ícone: PO + Design decidiram (DESIGN_SYSTEM › Marca) |
| U-02 | Publicar na Play Store? | ✅ Não por enquanto: distribuição por **APK** (usuário) |
| U-03 | Paleta/tipografia | ✅ Print enviado: `#6667FD` `#66FDB1` `#1C1A26` `#000000`, fonte Satoshi |
| U-04 | Licença do código | ✅ Usuário pediu a mais segura por ora → **proprietária** (todos os direitos reservados). Reversível: pode virar Apache-2.0 depois |
| U-05 | Transmissão ao vivo (I-22)? Exige internet e login | ⏳ Pendente. Recomendação do PO: não por ora, manter \"nada sai do aparelho\" |

## Log de decisões do PO
- 2026-11-22: v0.5 (ciclo 8) com RN-16..19. A qualidade vale também para o replay, já que o codificador é um só. A narração não sai no alto-falante (microfonia). O timer não persiste, para uma gravação esquecida não parar sozinha numa sessão futura.
- 2026-11-15: v0.4 (ciclo 7) com RN-13..15. O replay compartilha o codificador com a gravação (ADR-007), em vez de rodar um segundo encoder: metade da CPU e da bateria. O teto de memória filtra as durações em vez de baixar a qualidade.
- 2026-11-14: Roadmap de recursos aprovado pelo usuário (docs/ROADMAP.md, I-00..I-22). O ícone v2 (ICON_REDESIGN.md) entra no ciclo 6. O ícone de notificação fica para B-09 e o da Play Store para quando U-02 for reaberta. Girar/espelhar vale para a gravação; zoom, guias e cor só na tela.
- 2026-11-13: Design system v0.2 (redesign do usuário via Claude Design) substitui o v0.1. Sem blur (Compose não tem backdrop blur), mono do sistema em vez de JetBrains Mono, ícones próprios em vez de icons-extended. Só erros que pedem ação (gravação falhou, falha ao abrir) ficam até tocar; o resto some em 4 s. Detalhes em DESIGN_SYSTEM.md §11.
- 2026-11-12: Android primeiro (maior base com USB host/OTG). minSdk 29 (Android 10): MediaStore sem permissão de armazenamento, cobre ~90% dos aparelhos ativos.
- 2026-11-12: MJPEG-only no MVP — é o formato de 1080p em praticamente todas as placas baratas.
- 2026-11-13: YUY2 entra (ciclo 4): muitas placas só oferecem certos modos em YUY2; RN-03 continua preferindo a maior resolução MJPEG.
  Formato não é persistido: ao reconectar, uma resolução que existe nos dois formatos volta em MJPEG (melhor desempenho). Revisitar só se usuários pedirem.
- 2026-11-12: Distribuição só por APK (U-02) → sem loja/política de privacidade por ora; APK release assinado localmente (README).
- 2026-11-12: Licença proprietária (U-04): fechar é reversível, abrir não. Dependências (MIT/Apache/FFL) são compatíveis.
