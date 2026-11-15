# Releases (APK para baixar no celular)

Cada tag `vX.Y.Z` enviada ao GitHub dispara [.github/workflows/release.yml](../.github/workflows/release.yml), que:
1. roda os testes e compila o **APK release** (R8 ligado, ~3 MB);
2. assina com a **chave de release** do projeto e confere a assinatura (`apksigner verify`);
3. publica em **Releases** o `ScreenMirror-vX.Y.Z.apk` e o `.sha256`.

O `versionCode` é o número do run, então **cada release instala por cima da anterior**, sem desinstalar.

## Chave de assinatura (uma vez)
| O quê | Onde |
|---|---|
| Keystore | `D:\DevTools\keys\screen-mirror-release.jks` (alias `screen-mirror`, RSA 4096, PKCS12) |
| Senha + config local | `keystore.properties` na raiz do projeto (**gitignored**) |
| Valores para o GitHub | `D:\DevTools\keys\github-secrets.txt` (apague depois de cadastrar) |
| Certificado (SHA-256) | `1e6fe217ddcc45e6f5910fb2383d846b7b062e2c519e6bbeb437ef5c616581ce` |

> ⚠️ **Faça backup do `.jks` e da senha (ex.: Bitwarden).** Se perder, nenhum APK novo instala por cima do já
> instalado: será preciso desinstalar (perdendo as configurações) e trocar a chave.

### Cadastrar os secrets no GitHub
Em *Settings › Secrets and variables › Actions › New repository secret*, crie os 4 secrets com os valores de
`github-secrets.txt`: `SM_KEYSTORE_BASE64`, `SM_KEYSTORE_PASSWORD`, `SM_KEY_ALIAS`, `SM_KEY_PASSWORD`.
Os secrets só ficam disponíveis no workflow de release (tags), nunca em pull requests.

## Publicar uma versão
**Patch notes são obrigatórias.** Antes da tag, acrescente no topo do [CHANGELOG.md](../CHANGELOG.md) a seção
`## vX.Y.Z — AAAA-MM-DD` com "Novo" e "Corrigido", escrita para quem usa o app (sem termos técnicos).
O workflow usa essa seção como texto da release e **falha** se ela não existir.
```bash
git checkout main && git pull          # releases saem da main, depois do CI verde
git tag v0.1.0
git push origin v0.1.0
```
Acompanhe em *Actions › Release*. Em ~10 min a versão aparece em *Releases*.

## Baixar no celular
1. No navegador do celular, entre na sua conta do GitHub (o repositório é **privado**: sem login o download dá 404).
2. Abra `https://github.com/Mathh19/screen-mirror/releases/latest` e toque em `ScreenMirror-vX.Y.Z.apk`.
3. Instale (permita "instalar apps desconhecidos" para o navegador na primeira vez). Detalhes: [TESTE_NO_CELULAR.md](TESTE_NO_CELULAR.md).

## Build release local
Com `keystore.properties` presente: `./gradlew :app:assembleRelease` → `app/build/outputs/apk/release/app-release.apk` (assinado).
Sem ele, o APK release sai sem assinatura (não instala).
