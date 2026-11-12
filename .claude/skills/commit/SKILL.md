---
name: commit
description: Cria commits no padrão do Screen Mirror — Conventional Commits, atômicos, autor = usuário, SEM trailer Co-Authored-By do Claude. Use sempre que for commitar neste repositório.
---
# Commit

Formato: `<tipo>(<escopo>): <resumo no imperativo, minúsculo, ≤72 chars>`
- tipos: `feat` `fix` `refactor` `perf` `test` `docs` `build` `ci` `chore` `style`
- escopos: `native` `usb` `media` `ui` `domain` `app` `build` `docs` `agents`
- corpo opcional (linha em branco antes): o **porquê**, refs `RN-xx` / `BUG-xx` / `SEC-xx`.

Regras:
1. Um assunto lógico por commit; `git add <arquivos>` explícitos (nunca `git add -A` às cegas). Confira `git diff --cached --stat`.
2. **Nunca** adicionar `Co-Authored-By: Claude` nem "Generated with Claude" — o único autor é o usuário (git config).
3. Nunca commitar na `main`, nunca `--no-verify`, nunca segredos (`local.properties`, keystores).
4. Mensagem multi-linha via heredoc:
   ```bash
   git commit -F - <<'MSG'
   fix(native): drop frames above size cap

   Enforces S-02 when the device lies about dwMaxVideoFrameSize.
   MSG
   ```
