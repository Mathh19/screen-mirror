# Avisos de terceiros

O código do Screen Mirror é proprietário (ver [LICENSE](LICENSE)). Ele usa os componentes abaixo, cada um sob sua licença.
Todas são compatíveis com distribuição em app fechado, desde que estes avisos acompanhem o APK (backlog B-13: tela "Licenças").

| Componente | Uso | Licença | Vai no APK |
|---|---|---|---|
| [jni](https://crates.io/crates/jni) 0.21.1 | ponte Rust ↔ Java | MIT OR Apache-2.0 | sim (compilado) |
| [libc](https://crates.io/crates/libc) 0.2.169 | chamadas `ioctl`/`poll` | MIT OR Apache-2.0 | sim (compilado) |
| AndroidX Activity, Jetpack Compose, Material 3 | UI | Apache-2.0 | sim |
| Kotlin stdlib | linguagem | Apache-2.0 | sim |
| [Satoshi](https://www.fontshare.com/fonts/satoshi) (Indian Type Foundry) | tipografia | ITF Free Font License 2.0 | sim, embutida (permitido pela seção 01). **Os arquivos não podem ser redistribuídos**: não ficam no repositório, são baixados da Fontshare no build |
| JUnit 4.13.2 | testes | EPL-1.0 | não |

Ao adicionar uma dependência, inclua uma linha aqui (regra do [CLAUDE.md](CLAUDE.md)).
