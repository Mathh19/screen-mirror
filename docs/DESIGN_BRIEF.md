# Screen Mirror — Brief de design

> Documento para quem vai **redesenhar a interface** sem conhecer o código.
> Descreve o app como ele é hoje (v0.1.6), o que precisa continuar funcionando e o que esperamos receber de volta.
> Fonte técnica detalhada, se precisar: [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) (tokens atuais) e [PRODUCT.md](PRODUCT.md) (regras).

---

## 1. O que é o app

**Screen Mirror** transforma um celular, tablet ou TV box Android em um **monitor HDMI portátil**.

```
[console / notebook / câmera / Raspberry Pi] ──HDMI──▶ [placa de captura USB] ──cabo USB-OTG──▶ [celular]
```

A pessoa liga a saída HDMI de um aparelho numa **placa de captura** barata (um adaptador HDMI→USB de ~R$ 50–100) e
conecta essa placa no celular. O app mostra a imagem **em tela cheia, com baixa latência**, toca o **som** no próprio
celular e permite **gravar** o que aparece.

É uma ferramenta, não uma rede social: abre, mostra o vídeo, sai da frente.

### Para quem
| Persona | Situação típica | O que importa |
|---|---|---|
| **Gamer portátil** | Joga Switch/PS/Xbox usando o celular ou tablet como tela | Latência baixa, 60 fps, som, UI que não atrapalha |
| **Técnico / maker** | Configura um Raspberry Pi ou servidor sem ter monitor por perto | "Plugar e ver", entender rápido se algo deu errado |
| **Criador de conteúdo** | Usa uma câmera com saída HDMI e grava o que vê | Gravação confiável, saber onde o arquivo foi salvo |

Público geral, **não técnico**: termos como "MJPEG", "YUY2", "UVC" e "isócrono" **nunca** aparecem na interface principal.
Se precisarem aparecer, ficam numa linha pequena de detalhe técnico, usada só para relatar problemas.

---

## 2. Princípios de design

1. **O vídeo é o conteúdo.** A UI é uma camada por cima do vídeo, discreta, e **some sozinha** após 4 s sem interação.
2. **Escuro sempre.** É um app de vídeo, normalmente usado em tela OLED, às vezes no escuro. Não há tema claro.
3. **Diagnóstico honesto.** Quando algo falha (sem som, a placa recusou o fps), o app diz **o que aconteceu** em
   linguagem simples e, em letra pequena, o motivo técnico. Isso já salvou várias rodadas de suporte.
4. **Funciona em qualquer tela.** Celular de 4,7" em pé, celular deitado, tablet de 12" e **TV com controle remoto (D-pad)**.
5. **Nada sai do aparelho.** Sem login, sem internet, sem anúncios.

---

## 3. Funcionalidades (em ordem de importância)

| # | Funcionalidade | Detalhes que afetam o design |
|---|---|---|
| 1 | **Exibir o vídeo em tela cheia** | Tela imersiva (sem barras do sistema). Tocar na tela mostra/esconde os controles. |
| 2 | **Escolher resolução** | Lista vem da placa (ex.: 1920×1080, 1280×720, 640×480…). Algumas existem em dois formatos; o 2º aparece como "· sem compressão". Resoluções que o app não suporta aparecem desabilitadas com "· não suportado". |
| 3 | **Escolher taxa de quadros (fps)** | Opções dependem da resolução (ex.: 60, 30, 25). A placa pode **ignorar** o pedido: aí o app avisa "pedido 60 fps · placa aplicou 30 fps". |
| 4 | **Tamanho da imagem** | 4 modos: **Ajustar** (barras pretas, sem cortar), **Preencher** (corta bordas), **Esticar** (distorce), **1:1** (pixel nativo). |
| 5 | **Som da placa no celular** | Liga/desliga, volume próprio, **medidor de nível** ao vivo (prova que o som está chegando). |
| 6 | **Gravar** | Botão vermelho. Grava vídeo + som em MP4 na galeria (Filmes/ScreenMirror). Timer visível enquanto grava. **Durante a gravação não dá para trocar resolução, fps nem ligar/desligar som** (regra de negócio): controles ficam desabilitados com a dica "Pare a gravação para alterar…". |
| 7 | **Indicadores** | Resolução e fps ativos, **fps reais** medidos, ponto "ao vivo", timer de gravação. |
| 8 | **Lembrar configurações** | Ao reabrir, volta com a última resolução/fps/modo de tela/som. |
| 9 | **Sobre / licenças** | Nome, versão e lista de licenças de código aberto (exigência legal). |

---

## 4. Telas e estados atuais

O app tem **uma tela principal** com camadas por cima do vídeo e **um painel de ajustes**. Não há navegação entre telas.

### 4.1 Sem placa / conectando (estado vazio)
Fundo preto, card centralizado com um **anel em gradiente** (gira enquanto conecta) + título + instrução.

| Estado | Título | Texto |
|---|---|---|
| Sem placa | Conecte a placa de captura | Ligue o cabo HDMI na placa e a placa no aparelho via USB-OTG. |
| Aguardando permissão | Permita o acesso à placa | Aceite o pedido de permissão USB para exibir o sinal. |
| Conectando | Conectando… | Negociando resolução com a placa de captura. |

Antes do vídeo aparecer, o **Android** mostra até 3 diálogos do sistema, que não podemos estilizar: **Câmera**, que é
obrigatória porque o Android trata a placa como câmera; **acesso ao dispositivo USB**; e **Microfone**, que é opcional.
**Oportunidade:** uma tela ou card de explicação *antes* desses diálogos, para o usuário não estranhar o pedido de "câmera".

### 4.2 Assistindo: controles visíveis (overlay)
- **Topo, centralizado: pill de status.** Ponto verde ("ao vivo") ou vermelho pulsando (gravando) ·
  `1920×1080 · 60 fps` · `58 fps reais` (só em telas largas).
- **Logo abaixo: avisos** (ver 4.4), quando houver.
- **Rodapé (celular em pé) ou canto inferior direito (telas largas):** botão redondo **⚙ Ajustes** + **botão de gravar**
  (círculo vermelho; gravando vira quadrado, com o timer `00:42` em número grande ao lado).
- Tocar no vídeo esconde tudo; tocar de novo mostra.

### 4.3 Painel de ajustes
- Celular em pé (< 600dp de largura): **folha que sobe de baixo**, até 70% da altura, rolável.
- Telas largas (≥ 600dp: celular deitado, tablet, TV): **painel lateral direito** de 360dp. O pill e os botões se deslocam
  para não ficarem cobertos.

Conteúdo, de cima para baixo:

| Seção | Controle | Observações |
|---|---|---|
| Cabeçalho | "Ajustes" + botão fechar | |
| (se gravando) | Aviso "Pare a gravação para alterar resolução, fps ou áudio" | amarelo |
| **RESOLUÇÃO** | Linha de chips selecionáveis, **rola na horizontal** | rótulos tipo `1280×720`, `1280×720 · sem compressão`, `3840×2160 · não suportado` (desabilitado) |
| **TAXA DE QUADROS** | Chips `60 fps`, `30 fps`… | depende da resolução |
| **TELA** | Chips Ajustar · Preencher · Esticar · 1:1 | |
| **ÁUDIO** | Linha "Som da placa" + chave liga/desliga; slider de volume; status + medidor | ver estados abaixo |
| **SOBRE** | "Screen Mirror 0.1.6"; botão "Licenças de código aberto" | abre um diálogo rolável |

**Estados do áudio** (texto pequeno sob a chave):
| Situação | Texto |
|---|---|
| Iniciando | Conectando ao áudio… |
| Funcionando, com som | Recebendo áudio de {nome da placa} + barra de nível em gradiente se movendo |
| Funcionando, mas silencioso | Conectado a {nome} — sem som chegando |
| Sem permissão | Sem permissão de microfone — o vídeo segue funcionando |
| Placa sem áudio | A placa não expôs entrada de áudio |
| Falha | Falha ao iniciar o áudio + linha técnica pequena |

### 4.4 Avisos (cards pequenos sob o pill de status)
Cada aviso tem **ponto de cor** (verde = sucesso, amarelo = atenção, vermelho = erro), mensagem e, opcionalmente,
**uma linha técnica pequena** de no máximo 2 linhas, com reticências. **Erros ficam até o usuário tocar**; informativos somem em 4 s.

| Aviso | Mensagem | Cor |
|---|---|---|
| Gravação salva | Gravação salva em Filmes/ScreenMirror | verde |
| Gravação falhou | Não foi possível gravar nesta resolução | vermelho |
| Pouco espaço | Pouco espaço livre (mínimo 500 MB) | amarelo |
| Sinal perdido | Sinal perdido (+ motivo técnico) | amarelo |
| Formato não suportado | A placa usa um formato de vídeo ainda não suportado | amarelo |
| Falha ao abrir | Não foi possível abrir a placa | vermelho |
| Modo recusado | A placa recusou essa resolução/fps | amarelo |
| Permissão negada | Permissão negada — reconecte a placa para tentar de novo | amarelo |
| fps ajustado | A placa não aceitou essa taxa de quadros (+ "pedido 60 fps · placa aplicou 30 fps") | amarelo, informativo |

### 4.5 TV / controle remoto (D-pad)
Tudo precisa ser alcançável só com setas + OK + Voltar:
- Foco **sempre visível** (hoje: borda clara de 2dp).
- Abrir ajustes coloca o foco no 1º controle do painel; fechar (botão ou Voltar) devolve o foco a "Ajustes".
- Os controles somem após 4 s; qualquer tecla os traz de volta.
- O app tem banner próprio no launcher da Android TV.

---

## 5. Fluxos principais

1. **Primeira vez:** liga a placa → Android pergunta "Abrir Screen Mirror?" → permissões (câmera, USB, microfone) →
   "Conectando…" → vídeo. *Hoje não há explicação antes das permissões.*
2. **Trocar resolução/fps:** toca no vídeo → ⚙ → chip → vídeo reinicia em ≤ 2 s. Se a placa recusar, volta ao modo anterior com aviso.
3. **Gravar:** toca no vídeo → ⏺ → ponto vermelho pulsando + timer → ⏹ → aviso "Gravação salva em Filmes/ScreenMirror".
   *Hoje não há atalho para abrir o vídeo gravado.*
4. **Desconectar a placa:** grava o que estava em andamento (nunca perde o arquivo) → volta ao estado vazio.
5. **Algo deu errado:** aviso com linguagem simples + linha técnica → o usuário manda print para o suporte (nós).

---

## 6. Identidade visual atual

- **Referência escolhida pelo dono do projeto:** Dribbble "AI-Enhanced E-commerce Data-Driven Platform / Revenue Pulse AI"
  (o print vai anexado junto). Elementos: fundo preto, cards escuros com borda sutil, gradiente violeta→menta,
  anel luminoso, legendas em MAIÚSCULAS violeta, números grandes em negrito, pill "● LIVE" verde.
- **Paleta:** `#000000` fundo · `#1C1A26` cards (90% opaco sobre o vídeo) · violeta `#6667FD` · menta `#66FDB1` ·
  vermelho de gravação/erro `#FF4D6D` · amarelo de aviso `#FBBF24` · texto `#F7F7FB` / `#A6A4B8`.
- **Tipografia:** **Satoshi** (Regular/Medium/Bold). A escala atual: métrica 28/Bold, título 18/Bold, corpo 14/Medium,
  rótulo 12/Medium MAIÚSCULAS, legenda 12/Regular.
- **Ícone:** contorno de monitor com barras de "pulso de sinal" dentro, em gradiente violeta→menta sobre preto
  ([brand/icon.svg](brand/icon.svg)). Pode ser refinado.
- **Forma:** cards com raio 16dp, chips 12dp, botões redondos 56dp, botão de gravar 64dp; alvo de toque mínimo 48dp.

**O nome "Screen Mirror", a paleta e a fonte foram aprovados pelo dono**: evoluir, não trocar, salvo proposta forte e justificada.

---

## 7. O que pode melhorar (ponto de partida)

Liberdade total no layout e nos componentes; estes são problemas que já conhecemos:

1. **Onboarding / pré-permissões:** explicar por que pedimos "câmera" e o que é a placa/OTG, sem virar tutorial longo.
2. **Painel de ajustes** é uma lista de chips sem hierarquia: o mais usado (resolução/fps) e o raro (licenças)
   têm o mesmo peso. Talvez presets ("Melhor qualidade", "Menor atraso") + modo avançado.
3. **Chips de resolução** em tela pequena: cabem ~1,5 chips e nada indica que a linha rola.
4. **Gravação:** falta atalho para abrir/compartilhar o vídeo gravado e indicação de espaço/tempo restante.
5. **Pill de status** poderia mostrar o formato ("sem compressão") e qualidade do sinal de forma mais visual (o "fps reais" é o melhor indicador de saúde).
6. **Estado vazio** pode ensinar o encaixe físico (ilustração HDMI → placa → OTG → celular).
7. **Áudio:** o medidor ajuda muito no diagnóstico; poderia ficar visível fora do painel (ex.: mini-indicador no pill).
8. **TV:** hoje é o mesmo layout de tablet; uma variante "10 pés" (fontes e foco maiores) seria bem-vinda.

---

## 8. Restrições de implementação (para o design ser construível)

| Restrição | Por quê |
|---|---|
| Android 10+ (API 29), **Jetpack Compose + Material 3** | stack do app |
| **Blur/vidro fosco real só no Android 12+**; abaixo disso precisa de fallback (fundo escuro semitransparente) | API `RenderEffect` |
| Animações leves (fade/escala/cor). Nada que redesenhe pesado por cima do vídeo a 60 fps | o vídeo já usa a GPU no máximo |
| Fontes: **Satoshi** (já licenciada para embutir) ou qualquer fonte **OFL/Google Fonts**. Outras exigem checar licença | app é distribuído como APK |
| Ícones: Material Symbols ou SVGs próprios entregues junto | sem bibliotecas pesadas de ícones |
| Alvos de toque **≥ 48dp**, contraste de texto **≥ 4,5:1** (também sobre vídeo claro) | acessibilidade |
| Todo controle precisa funcionar com **D-pad** e ter estado de foco desenhado | Android TV |
| Textos em **português (pt-BR)**; prever ~30% a mais de largura para uma futura tradução | i18n no backlog |
| Sem login, internet, analytics ou anúncios | regra de negócio |

---

## 9. O que esperamos receber

1. **Tokens:** cores (hex + onde usar + contraste), escala tipográfica, espaçamentos, raios, sombras/brilhos, durações de animação.
2. **Componentes com todos os estados:** normal, pressionado, **foco (D-pad)**, selecionado, desabilitado, carregando. No mínimo:
   pill de status, aviso (sucesso/atenção/erro, com e sem linha técnica), botão de ajustes, botão de gravar (parado/gravando),
   chip de opção, controle de modo de tela, chave + slider + medidor de áudio, painel/folha de ajustes, estado vazio, diálogo de licenças.
3. **Telas** nos tamanhos:
   - celular em pé **360×800dp**
   - celular deitado **800×360dp**
   - tablet **1280×800dp**
   - TV **960×540dp** (1080p)

   Em cada tamanho: vazio, conectando, assistindo (controles visíveis e ocultos), ajustes abertos, gravando e com aviso de erro.
4. **Fluxo de primeira vez** (se propuser onboarding).
5. **Ícone/banner** revisados, se mexer na marca (ícone adaptativo 108dp com área segura de 66dp; banner de TV 320×180dp).
6. **Textos (copy)** finais em pt-BR para todos os estados das seções 4.1, 4.3 e 4.4.

Formato livre (Figma, imagens + especificação, HTML/Compose de referência). O que vier será traduzido para o design system
do app ([DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) e `ui/Theme.kt`) e implementado.

---

## Glossário (para o designer)
| Termo | Significado |
|---|---|
| Placa de captura | Adaptador HDMI→USB que transforma o sinal de vídeo em "webcam" |
| OTG | Adaptador que deixa o celular aceitar aparelhos USB |
| fps | Quadros por segundo; 60 é mais fluido, 30 é o comum |
| "Sem compressão" | Formato de vídeo bruto da placa (YUY2); mais fiel, mas costuma limitar resolução/fps |
| Latência | Atraso entre o console e a imagem no celular; em jogos, quanto menor melhor |
| D-pad | Setas + OK do controle remoto de TV |
