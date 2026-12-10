# Faah Recorder

[![Build](https://github.com/1fahh/teleprompter/actions/workflows/build.yml/badge.svg)](https://github.com/1fahh/teleprompter/actions/workflows/build.yml)

> **English:** an Android teleprompter that records you with the front camera while your script scrolls right under the lens, at the words-per-minute pace you choose. Kotlin, Jetpack Compose and CameraX. UI in Brazilian Portuguese. Download the APK from [Releases](https://github.com/1fahh/teleprompter/releases/latest).

Teleprompter para Android. Você escreve o roteiro, aperta Gravar e grava com a câmera frontal enquanto o texto rola logo abaixo da lente, no ritmo de palavras por minuto que você escolher. Cada take fica guardado dentro do roteiro, pronto para compartilhar ou salvar na galeria.

![Roteiros, editor, gravação, revisão e ajustes](docs/images/screens.png)

## Baixar

Baixe o `faah-recorder-<versão>.apk` em [Releases](https://github.com/1fahh/teleprompter/releases/latest), abra no celular e permita "instalar apps desconhecidos". Funciona do Android 10 em diante.

## O que ele faz

- Roteiros com busca, seleção de vários, renomear, copiar e apagar.
- Caixa de texto que você move e redimensiona, com uma linha vermelha de leitura colada na câmera.
- Rolagem automática por palavras por minuto, ou com o dedo.
- Gravar, pausar, descartar com o X e voltar o texto ao começo.
- Filtros de cor na GPU e controles de câmera: exposição, balanço de branco, ISO e obturador manuais, resolução, fps, estabilização e HDR.
- Takes com nome próprio, player próprio e ações em lote: compartilhar, salvar na galeria e apagar.

## Como funciona

A explicação completa, com diagramas e as decisões de projeto, está em [`docs/WIKI.md`](docs/WIKI.md).

## Compilar

Precisa de um JDK 17 ou mais novo e do Android SDK (em `~/Android/Sdk` ou no `ANDROID_HOME`).

```bash
./scripts/gradle.sh :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

Esse APK sai assinado com a chave de desenvolvimento da sua máquina. As versões publicadas em Releases usam a chave de release do projeto, aplicada por `scripts/release.sh`, que fica fora do repositório.

## Testar

Os testes rodam num emulador Android 15 com câmera frontal emulada:

```bash
./verify/emulator.sh
./verify/smoke.sh     # grava, pausa, para e confere o vídeo
./verify/list.sh      # lista de roteiros
./verify/takes.sh     # gravações e player
```

## Créditos e licença

- Código sob a licença [MIT](LICENSE).
- Fonte [Inter](https://github.com/rsms/inter), sob a SIL Open Font License 1.1 ([`licenses/Inter-OFL.txt`](licenses/Inter-OFL.txt)). O app usa um recorte com os caracteres latinos.
- Ícones [Lucide](https://lucide.dev), sob a licença ISC, pela biblioteca `com.composables:icons-lucide-android`.
