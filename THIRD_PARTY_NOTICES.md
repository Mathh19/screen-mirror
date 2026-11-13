# Avisos de terceiros

O código do Screen Mirror é proprietário (ver [LICENSE](LICENSE)). Ele usa os componentes abaixo, cada um sob sua licença.
Todas são compatíveis com distribuição em app fechado. Os componentes de licença dupla são usados sob Apache-2.0, então um único texto
(`app/src/main/res/raw/license_apache_2_0.txt`, cópia oficial de apache.org) cobre todos; o app o exibe em Ajustes › Sobre › Licenças.

| Componente | Uso | Licença | Vai no APK |
|---|---|---|---|
| [jni](https://crates.io/crates/jni) 0.21.1 | ponte Rust ↔ Java | MIT OR Apache-2.0 → usado sob **Apache-2.0** | sim (compilado) |
| [libc](https://crates.io/crates/libc) 0.2.169 | chamadas `ioctl`/`poll` | MIT OR Apache-2.0 → usado sob **Apache-2.0** | sim (compilado) |
| AndroidX Activity, Jetpack Compose, Material 3 (+ desenhos de Material Icons copiados em `ui/Icons.kt`) | UI | Apache-2.0 | sim |
| Kotlin stdlib | linguagem | Apache-2.0 | sim |
| kotlinx-coroutines | `delay`/efeitos na UI (via Compose) | Apache-2.0 | sim |
| [Satoshi](https://www.fontshare.com/fonts/satoshi) (Indian Type Foundry) | tipografia | ITF Free Font License 2.0 | sim, embutida (permitido pela seção 01). **Os arquivos não podem ser redistribuídos**: não ficam no repositório, são baixados da Fontshare no build |
| JUnit 4.13.2 | testes | EPL-1.0 | não |

Ao adicionar uma dependência, inclua uma linha aqui (regra do [CLAUDE.md](CLAUDE.md)).
