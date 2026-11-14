# Screen Mirror — Guia para agentes

App Android que transforma celular/tablet/TV box em **monitor HDMI** via placa de captura USB (UVC/UAC).
Leia **só o que a tarefa exige** — os docs abaixo são a fonte da verdade; não duplique conteúdo entre eles.

## Mapa de contexto (leia nesta ordem, pare quando tiver o suficiente)
| Arquivo | Dono | Quando ler |
|---|---|---|
| [docs/STATUS.md](docs/STATUS.md) | PO | **Sempre primeiro.** Ponto de retomada, backlog, próximo passo. |
| [docs/ROADMAP.md](docs/ROADMAP.md) | PO | Recursos aprovados (I-xx) por versão. O ciclo pega a próxima versão daqui. |
| [docs/PRODUCT.md](docs/PRODUCT.md) | PO | Regras de negócio (RN-xx), requisitos (RF-xx), critérios de aceite. |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Dev | Stack, ADRs, camadas, threads, fluxo de dados. |
| [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md) | Design | Tokens, componentes, breakpoints, checklist de fidelidade. |
| [docs/DESIGN_BRIEF.md](docs/DESIGN_BRIEF.md) | Design | Brief do app para redesign externo (telas, estados, textos, restrições, entregáveis). |
| [docs/ICON_REDESIGN.md](docs/ICON_REDESIGN.md) | Design | Especificação do ícone v2 (I-00). |
| [docs/QA.md](docs/QA.md) | QA | Casos de teste, matriz de dispositivos, template de bug. |
| [docs/TESTE_NO_CELULAR.md](docs/TESTE_NO_CELULAR.md) | QA | Instalar o APK no aparelho, roteiro rápido, coletar logs (adb sem fio). |
| [docs/RELEASE.md](docs/RELEASE.md) | Dev | Publicar versão (tag → APK assinado em Releases), chave de assinatura, secrets. |
| [docs/SECURITY.md](docs/SECURITY.md) | Segurança | Modelo de ameaças, controles, checklist. |

## Agentes ([.claude/agents/](.claude/agents/))
- **po** — coordena, decide produto/regras de negócio, divide demandas, só escala ao usuário o que só ele pode decidir.
- **dev** — implementa (Kotlin + Rust), arquitetura limpa, performance, segurança.
- **design** — design system, UI/UX responsiva, revisa fidelidade do que o dev implementou.
- **qa** — valida regras de negócio e bugs; reporta falhas.
- **security** — revisa/ataca o app; reporta vulnerabilidades.

Fluxo: rode a skill `/cycle` (a sessão principal assume o papel de PO e despacha os demais).
Subagentes não criam subagentes — por isso o PO roda na sessão principal.

## Regras inegociáveis
1. **Commits**: Conventional Commits (`feat(ui): ...`, `fix(native): ...`), um assunto lógico por commit, imperativo, ≤72 chars.
   **Sem trailer `Co-Authored-By` do Claude** — o único autor é o usuário (git config local). Use a skill `/commit`.
2. Nunca commitar direto na `main`; trabalhe em `feat/*` / `fix/*`.
3. Dependências: só de fonte oficial e mantida (AndroidX/Google, crates com manutenção ativa). Nova dependência = ADR em ARCHITECTURE.md + linha em THIRD_PARTY_NOTICES.md.
   Código é **proprietário** (LICENSE): nunca copiar código de terceiros com licença incompatível (GPL etc.).
4. Todo dado vindo do dispositivo USB é **não confiável**: validar tamanhos/limites antes de usar.
5. Lógica não trivial deixa um teste (JVM em `app/src/test`, Rust em `native/src` com `#[cfg(test)]`).
6. Sem abstração especulativa: nada de interface com uma implementação só. Atalhos deliberados levam comentário `ponytail:` dizendo o teto e o caminho de evolução.

## Economia de tokens / retomada
- Leia arquivos por trecho (offset/limit, Grep) em vez de inteiros quando possível.
- Relatórios de agentes: curtos, em lista, com `arquivo:linha`. Sem repetir o que já está nos docs.
- **Ao fim de cada tarefa ou se o contexto estiver acabando: rode `/handoff`** (atualiza STATUS.md + commit). A próxima sessão começa lendo só STATUS.md.

## Comandos
```bash
# testes rápidos (sem aparelho)
cd native && cargo test            # parser UVC (Rust)
./gradlew :app:testDebugUnitTest   # lógica Kotlin pura
# build completo (precisa Android SDK + NDK + rustup + cargo-ndk)
./gradlew :app:assembleDebug
```
