# Faah Recorder: como o app funciona

Este documento explica o que foi construído, como as peças se encaixam e por que cada decisão foi tomada. Ele serve para você entender o app e para quem for mexer no código depois.

## O que o app faz

Você escreve ou cola um roteiro, aperta Gravar e grava com a câmera frontal. O texto rola sozinho logo abaixo da câmera, no ritmo de palavras por minuto que você escolher. Cada gravação (take) fica guardada dentro do roteiro. De lá você compartilha ou salva na galeria.

## Por que Kotlin nativo

O Poco X7 Pro é Android. Kotlin com Jetpack Compose é a forma oficial do Google de fazer apps Android hoje.

- **Desempenho.** Não existe camada de tradução entre o app e o sistema, como existe no Flutter (Dart) ou no React Native.
- **Câmera.** O CameraX (biblioteca oficial de câmera) dá acesso direto a gravar, pausar, retomar, estabilização, HDR, taxa de quadros e aos controles do Camera2 (ISO, obturador, balanço de branco).
- **Filtros.** O vídeo passa por um shader OpenGL na GPU antes de chegar na tela e no arquivo.

Flutter só valeria a pena se você também quisesse o app no iPhone.

## Mapa do código

```mermaid
flowchart TD
    subgraph App
        MA[MainActivity<br/>tela cheia e textos compartilhados] --> NAV[AppNav<br/>rotas]
    end
    NAV --> L[ScriptListScreen<br/>Roteiros]
    NAV --> E[ScriptEditorScreen<br/>Texto e Gravações]
    NAV --> R[RecordScreen<br/>Gravar]
    NAV --> V[TakeReviewScreen<br/>Revisão]

    subgraph Dados
        REPO[ScriptRepository<br/>scripts.json + pasta de takes]
        SET[SettingsStore<br/>SharedPreferences]
    end

    subgraph Câmera
        ENG[CameraEngine<br/>CameraX + máquina de estados]
        RES[resolve<br/>regras e conflitos]
        LP[LookProcessor<br/>shader OpenGL]
    end

    L --> REPO
    E --> REPO
    V --> REPO
    R --> REPO
    R --> SET
    R --> ENG
    SET --> RES --> ENG
    ENG --> LP
    V --> EXP[VideoExport<br/>galeria e compartilhar]
    E --> EXP
```

São cerca de 5.400 linhas de Kotlin em `app/src/main/java/com/faah/recorder/`. A tela de gravar fica em `ui/record/`, dividida em `RecordScreen.kt` (orquestra), `TeleprompterBox.kt` (caixa de texto), `RecordControls.kt` (dock de botões), `SettingsSheet.kt` (folha de ajustes) e `CameraPanel.kt` (aba Câmera).

## Os dados

Um roteiro (`Script`) tem título, texto e uma lista de takes. Um take (`Take`) aponta para um arquivo `.mp4`, ou `.m4a` se for um take só de voz. Ele guarda número, duração, tamanho, o tipo (`kind`) e, se você salvou, o endereço dele na galeria. Um take antigo, sem `kind` gravado, é lido como vídeo.

- Os roteiros ficam num único arquivo `scripts.json` dentro do app.
- Os vídeos ficam em `Android/data/com.faah.recorder/files/Movies/takes/<roteiro>/`.
- O número do take é estável. Apagar o Take 2 não transforma o Take 3 em Take 2.
- Salvar na galeria copia o vídeo para `Movies/Faah Recorder`. Apagar o take no app não apaga a cópia da galeria.
- Desinstalar o app apaga os takes que não foram salvos na galeria. É assim que o Android trata a pasta `Android/data`.

## A gravação é uma máquina de estados

Em vez de vários "flags" soltos (gravando, pausado, contando), existe um único estado, `RecState`. A tela inteira reage a ele.

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Countdown: Gravar
    Countdown --> Recording: contagem acabou
    Countdown --> Idle: X
    Recording --> Paused: Pausar
    Paused --> Recording: Continuar
    Recording --> Finalizing: Parar ou X
    Paused --> Finalizing: Parar ou X
    Finalizing --> Idle: arquivo salvo ou apagado
```

Cada take termina com um resultado só, entregue uma única vez.

- `Saved` abre a revisão.
- `Discarded` vem do X. O arquivo é apagado e o texto volta ao começo.
- `Failed` mostra o erro. Um take curto demais vira "Gravação curta demais. Tente de novo."

O `CameraEngine` guarda o take atual num único objeto (arquivo, callback e gravação). Isso evita a corrida mais perigosa do app, que é apertar X ou Parar exatamente no fim da contagem. O validador testou 28 toques nessa janela e nenhum deixou arquivo órfão.

## Como a rolagem acompanha as palavras por minuto

A velocidade em pixels por segundo é a altura do texto dividida pelo número de palavras, vezes palavras por minuto, dividido por 60 (`TeleprompterBox.kt`). Ela usa a altura real do texto na tela. Mudar a fonte ou a largura da caixa mantém o mesmo ritmo de leitura. O avanço acontece a cada quadro da tela (até 120 por segundo no Poco), por isso o texto desliza liso. Se você arrasta com o dedo, a rolagem automática espera e continua de onde você soltou.

No emulador, 24 palavras a 140 palavras/min chegaram ao fim em 10,4 s. A conta dá 10,3 s.

## Filtros e "câmera pro"

```mermaid
flowchart LR
    CAM[Sensor frontal] --> OES[Textura da câmera]
    OES --> SH[Shader do look<br/>exposição, contraste, saturação,<br/>temperatura, tint, fade, vinheta, split tone]
    SH --> PREV[Preview na tela]
    SH --> ENC[Encoder de vídeo<br/>arquivo .mp4]
```

O filtro roda na GPU e é o mesmo para a tela e para o arquivo. O que você vê é o que grava. Trocar de filtro é instantâneo, inclusive no meio de uma gravação, porque só mudam números no shader. No emulador, o filtro P&B deixou o preview e o arquivo gravado com saturação 0.

As opções de câmera passam por uma função só, `resolve()` em `camera/CameraConfig.kt`. Ela decide o que de fato é aplicado conforme o que a câmera do aparelho suporta.

| Você escolhe | O que acontece se não der |
|---|---|
| 4K, 60 fps | Cai para a maior resolução e fps suportados |
| HDR 10-bit | Desliga os filtros (o shader é de 8 bits) |
| ISO e obturador manuais | Só aparecem se a câmera frontal tiver controle manual. Desligam o ajuste de exposição e o realce em pouca luz |
| Balanço de branco | Só os modos que a câmera oferece |

Opções que exigem religar a câmera (resolução, fps, qualidade, estabilização, HDR, espelhar) ficam travadas durante a gravação. As outras mudam ao vivo.

O preview é sempre espelhado, como um espelho. A opção "Espelhar o vídeo gravado" muda só o arquivo. Desligada, o vídeo sai do jeito que as outras pessoas te veem.

## Deitado

Em "Deitado", a caixa de texto fica do lado da câmera e o dock vai para o lado oposto. Os dois sentidos de paisagem funcionam. O botão Gravar fica sempre junto à borda da tela, e a folha de ajustes abre como painel lateral para não cobrir o texto.

## Modo só voz

Na tela de gravar, o seletor Vídeo ou Voz escolhe o tipo de take. No modo voz o teleprompter rola igual, mas só o microfone grava. A câmera é desligada e a bolinha de privacidade apaga.

```mermaid
flowchart LR
    R["RecordScreen<br/>modo Vídeo ou Voz"] --> TR["TakeRecorder<br/>mesma interface"]
    TR --> CE["CameraEngine<br/>CameraX, arquivo .mp4"]
    TR --> AE["AudioEngine<br/>MediaRecorder, arquivo .m4a"]
    R -->|modo Voz| OFF["unbind<br/>câmera desligada"]
    OFF -.-> CE
```

A tela guarda os dois motores e escolhe um pelo modo. Os dois implementam `TakeRecorder`, então botões, contagem, pausa e revisão não sabem qual está ativo. O `AudioEngine` segue a mesma máquina de estados de `RecState`, e cada take termina com um único resultado, como no vídeo.

**O que grava.** Um arquivo MPEG-4 com áudio AAC, 48 kHz, mono e 128 kbps. Dá cerca de 1 MB por minuto.

**Onde fica.** O take vai para a mesma pasta dos vídeos, com extensão `.m4a`. Ao salvar na galeria, o arquivo entra no acervo de áudio. O caminho é `Recordings/Faah Recorder` no Android 12 ou mais novo, e `Music/Faah Recorder` no Android 10 e 11. Compartilhar envia o arquivo como `audio/mp4`.

**Por que MediaRecorder e não CameraX.** O CameraX só grava áudio junto com um vídeo. Sem câmera, o `VideoCapture` não tem o que gravar. O `MediaRecorder` grava o microfone sozinho e tem pausa e retomada, então o `AudioEngine` pode seguir o mesmo contrato do `CameraEngine`.

**Regras.**

- O seletor só aparece com a gravação parada.
- O modo fica nos ajustes, então a próxima gravação abre no mesmo modo.
- Sem permissão de câmera, o modo voz continua disponível. Sem permissão de microfone, o modo voz pede o microfone e não mostra a tela de gravar.
- Sair da tela durante uma gravação de voz salva o take, como no vídeo. Em segundo plano o Android silencia o microfone de um app que não está na frente, então a gravação termina ao sair.
- Na revisão, um take de voz mostra o microfone no lugar do vídeo. Os controles ficam sempre visíveis, porque não há imagem para cobrir.

## Movimento e transições

Todo movimento do app sai de um arquivo só, `ui/theme/Motion.kt`. As regras vêm das skills de animação do Emil Kowalski (escritas para web) e das diretrizes de movimento da Apple, traduzidas para Compose.

| Regra | Como aparece no app |
|---|---|
| Resposta no toque, não no soltar | Botões, cards e linhas encolhem para 97% no instante em que o dedo encosta (`Modifier.pressScale`) |
| Entrar e sair com ease-out forte, nunca ease-in | `Motion.EaseOut` = cubic-bezier(0.23, 1, 0.32, 1) |
| Movimento de interface abaixo de 300 ms | Toque 120 ms, chips e avisos 180 ms, barras e trocas de conteúdo 240 ms, telas 300 ms |
| Mola sem quique para o que se toca | `Motion.settle()`: amortecimento 1.0. Usada no botão de gravar que vira quadrado e no controle da linha do tempo do vídeo |
| Mesmo caminho na ida e na volta | Uma tela que entra pela direita sai pela direita. O gesto de voltar do Android mostra a tela anterior enquanto você arrasta, e dá para desistir no meio |
| Nada surge do zero | Marcas de seleção e ícones entram de 80% com fade, nunca de escala 0 |
| Sem animação no que se repete muito | Os botões de ppm e letra só respondem ao toque. Digitar não anima nada |
| Vibração só no que importa | Ao começar a gravar, ao salvar um take, ao descartar com o X e ao segurar para selecionar |

```mermaid
flowchart LR
    M[Motion.kt<br/>curvas, durações, molas] --> N[AppNav<br/>transições de tela]
    M --> L[Lista e Gravações<br/>seleção, itens que se movem]
    M --> R[Gravar<br/>botão, contagem, avisos]
    M --> P[Player<br/>controles e linha do tempo]
```

O Android tem a opção "Remover animações" nas configurações de acessibilidade. O Compose a respeita sozinho, então quem desliga animações vê tudo instantâneo.

## Como o app foi construído

O trabalho foi dividido para vários agentes em paralelo sem que um pisasse no código do outro.

```mermaid
flowchart TD
    C[Contrato: tipos, assinaturas, tema, SPEC] --> S1[data]
    C --> S2[engine]
    C --> S3[looks GL]
    C --> S4[telas]
    C --> S5[gravar]
    C --> S6[painel câmera]
    S1 & S2 & S3 & S4 & S5 & S6 --> I[Integração<br/>merge + build + lint]
    I --> VAL[Validação Opus<br/>revisão + emulador]
    VAL -->|achados| FIX[Correção Haiku]
    FIX --> VAL
```

1. Primeiro veio o contrato. Tipos de dados, assinaturas públicas e uma especificação das telas, tudo compilando com stubs. A especificação e o protótipo da primeira versão ficaram no histórico do git (commit `21d4e0b`), porque o app já mudou bastante desde então.
2. Seis agentes Haiku 5.5 (esforço xhigh) implementaram cada fatia, cada um no seu worktree do git, checando a compilação.
3. Um agente integrou as fatias, corrigiu o lint e deixou o build verde.
4. Um Opus 5.5 validou contra a especificação e no emulador Android com câmera frontal emulada. Um Haiku corrigiu o que ele achou, em duas rodadas.
5. Os dois detalhes que sobraram (rolagem das abas de ajustes e dock deitado para a esquerda) foram corrigidos à mão e conferidos no emulador.

Foram 12 agentes, cerca de 2h20 de execução e 866 chamadas de ferramenta.

## Como ele foi verificado

Tudo em `verify/` roda contra um emulador Android 15 sem janela, com câmera frontal emulada.

| Script | O que prova |
|---|---|
| `emulator.sh` | Sobe o emulador `faah_test` e espera o boot |
| `smoke.sh [apk]` | Cria um roteiro, grava, pausa, continua, para e confere o `.mp4` com ffprobe |
| `race.sh` | Toques em X e Parar no fim da contagem não deixam arquivo órfão |
| `shorttake.sh` | Um take curto demais mostra a mensagem certa |
| `looks.sh` | Cada filtro muda as cores do preview |
| `mirror.sh` | O preview é espelhado e o arquivo segue a opção |
| `list.sh` | Busca sem acento, seleção, copiar, renomear e apagar roteiros, e a tela de Ajustes |
| `takes.sh` | Grava 3 takes e testa seleção, salvar na galeria, renomear, compartilhar vários, apagar e o player |
| `voice.sh` | Modo voz: câmera desligada, grava com pausa, confere o `.m4a` só com áudio, salva em Gravações e volta ao vídeo |
| `ui.py` | Toca em botões pelo nome acessível, sem depender de coordenadas |

O APK de release (com R8, 6,2 MB) passou no `smoke.sh`, e o filtro P&B funcionou nele.

## O que só o Poco pode confirmar

O emulador não tem o hardware real. Estes pontos dependem do aparelho.

- Se a câmera frontal do Poco oferece 4K, 60 fps, HDR, estabilização e controle manual de ISO e obturador. O app esconde o que não existir.
- Se o filtro funciona junto com o encoder de vídeo do Poco. Se falhar, o app desliga os filtros e avisa.
- O formato do áudio. O emulador gravou em AMR. No Poco deve sair AAC, mas isso não foi medido.
- A posição exata da caixa embaixo do furo da câmera.

## Decisões

| Decisão | Escolha | Por quê |
|---|---|---|
| Linguagem | Kotlin + Compose | Nativo, sem camada extra, acesso total ao CameraX |
| Filtros | Shader OpenGL próprio no CameraX | Não existe ponte pronta CameraX e Media3. Os efeitos de hardware (sépia, mono) são poucos e variam por aparelho |
| Preview | FILL_CENTER, tela cheia | Pedido do usuário. A câmera vai até o topo, sob o furo. O vídeo gravado continua 9:16 e tem cerca de 10% a mais de cada lado do que aparece na tela do Poco |
| Linha de leitura | Tracejado vermelho no topo da caixa, logo abaixo da câmera | O olhar fica o mais perto possível da lente. O texto acima da linha já foi lido e some |
| Tamanho da caixa | Alça em L no canto de baixo, sempre visível fora da gravação. Toque longo na caixa para mover | Mexer direto na caixa é mais rápido que abrir os Ajustes. Em pé ela cresce para os dois lados e continua centralizada sob a câmera |
| Lista de roteiros | Busca sem acento, segurar para selecionar vários, e Renomear, Copiar e Apagar numa barra embaixo | Padrão que o Android já ensina. A busca ignora acento e maiúsculas, então "camera" acha "Câmera". Copiar duplica o texto sem as gravações |
| Ajustes na tela inicial | Engrenagem no topo da lista abre as mesmas abas Teleprompter e Câmera da gravação | Um só componente de ajustes nos dois lugares. Fora da gravação a câmera só é consultada, não ligada |
| Compartilhar texto | MainActivity em `singleTop` | Sem isso, um segundo texto compartilhado com o app já aberto era descartado pelo Android |
| Gravações | Segurar um take seleciona. Renomear, Compartilhar, Baixar e Apagar valem para vários | O mesmo padrão da lista de roteiros. Um take pode ter nome próprio, que também vira o nome do arquivo na galeria |
| Player | Controles próprios em Compose sobre o vídeo, sem o menu de engrenagem do Media3 | O menu padrão saía cortado e com outra fonte. A linha do tempo segue o dedo, e a imagem do primeiro quadro aparece até o vídeo começar |
| Controles do texto | Play, velocidade e letra logo abaixo da caixa | Pedido do usuário. Ficam junto do texto que controlam. O dock embaixo ficou só com os controles de gravação |
| Espelho | Preview sempre espelhado, arquivo opcional | Você se vê como num espelho, e o vídeo sai como os outros te veem |
| Ajustes | Uma folha com abas Teleprompter e Câmera | O dock já tem 8 controles. Mais um botão não cabe em 390dp |
| Persistência | JSON + SharedPreferences | Poucos dados, sem precisar de banco |
| Modo só voz | `MediaRecorder` no lugar do CameraX | O CameraX só grava áudio junto com um vídeo. Sem câmera, o `MediaRecorder` grava o microfone sozinho em AAC |

## Como compilar e instalar

```bash
./scripts/gradle.sh :app:assembleDebug                         # compila a versão de teste
./scripts/gradle.sh :app:assembleRelease                       # compila a versão final
./verify/emulator.sh && ./verify/smoke.sh                      # testa no emulador
adb install -r app/build/outputs/apk/release/app-release.apk   # instala no celular
```

Para instalar no Poco pelo cabo:

1. Em Configurações, Sobre o telefone, toque 7 vezes na versão do sistema (HyperOS) para liberar as opções de desenvolvedor.
2. Em Configurações adicionais, Opções do desenvolvedor, ligue "Depuração USB" e "Instalar via USB". O HyperOS pede login na conta Xiaomi para esta segunda opção.
3. Conecte o cabo, aceite a chave do computador no celular e rode o `adb install`.

Sem cabo, copie o `app-release.apk` para o celular, abra pelo gerenciador de arquivos e permita "instalar apps desconhecidos" quando o sistema pedir.

## Assinatura e versões publicadas

O `assembleRelease` assina com a chave de desenvolvimento da máquina, para qualquer pessoa conseguir compilar e instalar. As versões em Releases passam por `scripts/release.sh`, que assina com a chave de release do projeto. A chave, as senhas e a prova de rotação ficam em `~/.config/faah-recorder/`, fora do repositório.

```mermaid
flowchart LR
    D[Chave de desenvolvimento<br/>assinou as primeiras versões] -->|prova de rotação<br/>debug-to-release.lineage| R[Chave de release<br/>assina as versões publicadas]
```

O Android só aceita atualizar um app se a assinatura nova for a mesma da anterior. A prova de rotação mostra que a chave de release é sucessora da de desenvolvimento, então um celular com uma versão antiga instalada recebe a nova como atualização normal e não perde roteiros nem takes. Faça backup da pasta `~/.config/faah-recorder/`: sem ela não dá para publicar uma atualização que instale por cima das anteriores.
