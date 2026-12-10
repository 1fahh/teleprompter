# Faah Recorder

Teleprompter para Android. Você escreve o roteiro, aperta Gravar e grava com a câmera frontal enquanto o texto rola logo abaixo da lente, no ritmo de palavras por minuto que você escolher. Cada take fica guardado dentro do roteiro, pronto para compartilhar ou salvar na galeria.

Feito em Kotlin com Jetpack Compose e CameraX, para o Poco X7 Pro (Android 15 ou mais novo, mínimo Android 10).

## O que ele faz

- Roteiros com busca, seleção de vários, renomear, copiar e apagar.
- Caixa de texto que você move e redimensiona, com uma linha vermelha de leitura colada na câmera.
- Rolagem automática por palavras por minuto, ou com o dedo.
- Gravar, pausar, descartar com o X e voltar o texto ao começo.
- Filtros de cor na GPU e controles de câmera (exposição, balanço de branco, ISO e obturador manuais, resolução, fps, estabilização, HDR).
- Takes com nome próprio, player próprio e ações em lote: compartilhar, salvar na galeria e apagar.

## Como funciona

A explicação completa, com diagramas e as decisões de projeto, está em [`docs/WIKI.md`](docs/WIKI.md).

## Compilar e instalar

Precisa do Android SDK em `~/Android/Sdk` e de um JDK 21.

```bash
./scripts/gradle.sh :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Testar

Os testes rodam num emulador Android 15 com câmera frontal emulada:

```bash
./verify/emulator.sh
./verify/smoke.sh     # grava, pausa, para e confere o vídeo
./verify/list.sh      # lista de roteiros
./verify/takes.sh     # gravações e player
```
