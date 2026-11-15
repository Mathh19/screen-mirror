# Segurança

> Dono: **Security**. Achados abertos vão para "Vulnerabilidades" em [STATUS.md](STATUS.md).

## Superfície de ataque
| Entrada | Confiança | Risco |
|---|---|---|
| Descritores USB (`getRawDescriptors`) | **não confiável** (dispositivo pode ser malicioso, ex. BadUSB) | parser com índice fora do limite, loop infinito (bLength = 0) |
| Payloads UVC isócronos/bulk | **não confiável** | estouro de buffer, consumo ilimitado de memória |
| Respostas de control transfer (probe/commit) | **não confiável** | tamanhos absurdos (`dwMaxVideoFrameSize`) → OOM |
| JPEG de quadro | **não confiável** | decodificado pelo `BitmapFactory` do sistema (patcheado via updates do Android) |
| Intents externas | app expõe só `MainActivity` (launcher + USB_DEVICE_ATTACHED) | intent spoofing |

## Controles obrigatórios
- **S-01** Parser de descritores: todo acesso checa limites; `bLength < 2` encerra o parse.
- **S-02** Tamanho máximo de quadro limitado (`MAX_FRAME_BYTES` = 16 MiB) independentemente do que a placa anuncia; quadro maior é descartado.
- **S-03** Cabeçalho de payload UVC validado (`2 ≤ bHeaderLength ≤ len`), pacotes inválidos descartados.
- **S-04** Código `unsafe` em Rust restrito ao módulo `usbfs` (ioctl), com comentário `SAFETY:` justificando cada bloco.
- **S-05** `PendingIntent` de permissão USB: intent explícita (`setPackage`) + `FLAG_MUTABLE` só porque o sistema precisa preencher o extra; receiver `RECEIVER_NOT_EXPORTED`. Ações da janela flutuante (I-09): `PendingIntent` explícito com `FLAG_IMMUTABLE` para o mesmo receiver; elas só silenciam ou salvam o replay, sem dados no intent.
- **S-06** Sem permissão `INTERNET` (RN-09). Permissões: `CAMERA` (o Android 9+ exige para dar acesso USB a dispositivos de vídeo) e `RECORD_AUDIO`, ambas pedidas em tempo de uso. `FOREGROUND_SERVICE` não usado.
- **S-12** Chave de release fora do repositório (`keystore.properties` gitignored; no CI via secrets, só no workflow de tags, apagada ao fim do job). Backup obrigatório.
- **S-11** `UsbDevice` vindo de extras de intent nunca é usado direto: resolve-se por `UsbManager.deviceList` (SEC-02). Receiver dinâmico protegido por permissão `signature` no API 29–32 (SEC-01).
- **S-07** `android:allowBackup="false"`, `exported` explícito em todos os componentes.
- **S-08** Arquivos gravados via `MediaStore` (escopo do app), sem caminhos arbitrários.
- **S-09** Release: R8/minify ligado; sem logs de dados de quadro.
- **S-10** Dependências fixadas em versão exata; revisar com `cargo audit` e Dependabot/Renovate antes de release. Artefatos baixados no build (fonte Satoshi) têm SHA-256 fixado.

## Checklist do revisor
- [ ] Novo código lendo bytes externos tem teste com entrada malformada/truncada.
- [ ] Nenhum `unwrap()`/`expect()` em caminho que processa dados do dispositivo (Rust).
- [ ] Nenhuma alocação proporcional a valor vindo do dispositivo sem teto.
- [ ] JNI: arrays checados por tamanho; nenhuma exceção Java pendente ignorada.
- [ ] Manifest: componentes `exported` revisados, sem permissões novas sem justificativa.

## Template de achado
```
SEC-xx [crítica|alta|média|baixa] título
Controle violado: S-xx · Local: caminho:linha
Cenário de exploração: …
Correção sugerida: …
```
