# Faah Recorder spec

Android teleprompter that records the user with the front camera of a Poco X7 Pro (Android 15, HyperOS, punch-hole camera at the top center).
The approved prototype is in `docs/prototype/*.dc.html` (HTML). Match its layout, copy (pt-BR), spacing and colors. All UI text is Brazilian Portuguese with correct accents.

## Contract (read-only for slice workers)

These files define the shapes every slice codes against. Do not edit them. If one blocks you, work around it inside your slice and say so in your report.

- `data/Script.kt` owns `Script`, `Take`, `countWords`, `estimateDurationMs`, `formatClock`.
- `data/Settings.kt` owns `PrompterSettings`, `BoxFrac`, `RecordOrientation`, `CameraSettings` and the camera enums.
- `camera/Looks.kt` owns the look registry. `camera/RecState.kt` owns the recording state machine and `RecResult`.
- `camera/CameraConfig.kt` owns `CameraCapabilities`, `BindConfig`, `LiveControls` and `resolve()`, the single place that decides what is applied.
- `ui/theme/Theme.kt` owns `Faah` colors, `Inter` and `FaahTheme`. `ui/Icons.kt` owns `Ic` and `LucideIcon` (add icons only if your slice needs one; that is the one allowed edit).
- `ui/AppNav.kt`, `MainActivity.kt`, `FaahApp.kt` own navigation and app wiring.
- Public signatures in the stub files (`CameraEngine`, `LookProcessor`/`LookEffect`, `ScriptRepository`, `SettingsStore`, `VideoExport`, the four screens, `CameraSettingsPanel`, `CameraOverlays`) are fixed. Keep every documented behavior in their KDoc.

## Screens

### 1. Roteiros (`ScriptListScreen`)
- Header "Roteiros" (32sp bold) and a line "N roteiros · leitura a {wpm} palavras/min" using the saved prompter wpm.
- Cards (Surface bg, 1dp Line border, 18dp radius): title, two-line preview of the body (Muted), a meta row with "{n} palavras", "~m:ss" (estimateDurationMs at the saved wpm) and "{n} takes" / "1 take" / "Sem gravações".
- Hint line at the end: "Escreveu o texto em outro app? Use “Compartilhar” e escolha o Faah: ele vira um roteiro novo."
- Empty state when there are no scripts: centered text "Nenhum roteiro ainda" plus a line telling the user to tap "Novo roteiro".
- Bottom pill button "Novo roteiro" (Text bg, Ink content, 56dp tall, full width minus 16dp margins) with a plus icon.

### 2. Roteiro (`ScriptEditorScreen`)
- Top bar: back, title "Roteiro", trash (asks "Apagar este roteiro?" in a bottom sheet, then deletes and goes back).
- Segmented tabs "Texto" and "Gravações · n".
- Texto: borderless title field (24sp bold, placeholder "Título") and borderless body field filling the space (17sp, 1.6 line height, placeholder "Cole ou escreva seu roteiro aqui…"). Footer "{n} palavras · ~m:ss a {wpm} palavras/min". Save edits with a 400 ms debounce and on dispose via `updateText`.
- Gravações: one row per take, newest first. Row: 54x72dp rounded thumbnail (first frame via `ThumbnailUtils.createVideoThumbnail` off the main thread, play glyph on top), "Take N", "{relative day}, HH:mm · m:ss", a "Na galeria" badge when saved, then icon buttons share, save to gallery, delete (delete confirms in a bottom sheet). Tapping the row opens the review. Empty state copy from the prototype.
- Bottom: red "Gravar" pill (Danger bg, white text, video icon), hidden while the keyboard is open.

### 3. Gravar (`RecordScreen`)
Full-screen black, immersive (system bars hidden, swipe to reveal), screen kept on, edge to edge into the display cutout.
- Camera preview: `PreviewView` in an `AndroidView`, `ScaleType.FIT_CENTER`, so the user sees exactly the 16:9 frame that is recorded.
- Teleprompter box (`TeleprompterBox`): positioned from `PrompterSettings.portraitBox`/`landscapeBox`, else the default.
  - Default portrait: x 3%, width 94%, top = bottom of the display cutout + 6dp (fallback 32dp), height 30% of the screen.
  - Default landscape: next to the camera's edge (cutout inset + 8dp), width 50%, top 22%, height 62%. When the camera is on the right (display rotation 270) mirror x so the stored box stays relative to the camera side.
  - Background black at `boxOpacity`, 18dp radius. Text white, Inter SemiBold, `fontSp`, line height 1.38, 18dp horizontal padding, paragraphs preserved. A bottom spacer of 80% of the box height lets the last line reach the top. Fade mask: 14dp at the top, from 60% to the bottom fading to 30% alpha. A 3dp progress bar at the bottom shows scroll progress.
  - Auto-scroll: speed in px/s = (text height px / word count) * wpm / 60, advanced every frame with `withFrameNanos` and `dispatchRawDelta`, clamped dt <= 100 ms. It changes live when wpm or font changes. Reaching the end stops scrolling and shows "Fim do roteiro".
  - Finger scroll always works. While the user is dragging, auto-scroll yields and continues from the new position afterwards.
  - Edit mode ("Mover e redimensionar a caixa" in the sheet): dashed white border, "Arraste para mover" pill, "Concluir" button, a 40dp resize handle at the bottom-right. Drag moves, the handle resizes (min 160x100dp), both clamped to the screen. Saved to settings on release.
- Dock: portrait at the bottom over a dark gradient scrim, landscape as columns on the side opposite the camera.
  - Row A: text play/pause (toggles auto-scroll only), the wpm stepper ("−", value + "ppm", "+", step 5, 60..300, repeats while held), the font stepper ("A" small, value + "letra", "A" large, step 2, 16..64).
  - Row B: back, X (52dp), record (76dp white ring with red dot; while active a red rounded square, content description "Parar"), pause (52dp, disabled when idle; descriptions "Pausar a gravação" / "Continuar a gravação"), settings (sliders icon, opens the sheet).
- Recording flow (state from `CameraEngine.state`):
  - Record: `startRecording(repo.newTakeFile(id), countdownSec, withAudio = mic permission granted)`. Countdown shows a 140sp number and "Toque no X para cancelar".
  - Entering Recording starts auto-scroll if `scrollWithRecording`. Paused pauses the scroll, resuming restores it if it was running.
  - Timer pill above the dock: blinking red dot + m:ss + a small 5-bar mic level meter from `audioLevel`. Paused shows "Pausado" in yellow.
  - X: when active or counting down calls `discard()` and shows "Take descartado. Texto de volta ao começo."; when idle only resets. Both stop auto-scroll and animate the text back to the top.
  - Stop: `stop()`. On `RecResult.Saved` call `repo.addTake` and `onTakeSaved(take.id)`. `Failed` shows the message as a toast and returns to idle.
  - System back while active opens a dialog "Gravação em andamento" with "Salvar", "Descartar", "Continuar gravando".
  - Lock the activity orientation (`SCREEN_ORIENTATION_LOCKED`) while active. Outside recording use `SCREEN_ORIENTATION_PORTRAIT` or `SCREEN_ORIENTATION_SENSOR_LANDSCAPE` from `PrompterSettings.orientation`. Restore `UNSPECIFIED` on dispose. Track display rotation with a `DisplayManager.DisplayListener` and pass it to `engine.setRotation`.
- Tap on the preview outside the box: focus and meter there (`previewView.meteringPointFactory`) with a 64dp focus ring that fades out. Long press locks (ring shows "AE/AF travado"); the next tap unlocks.
- Settings sheet (`ModalBottomSheet`, side sheet 400dp in landscape): tabs "Teleprompter" and "Câmera".
  - Teleprompter: sliders Velocidade (wpm), Tamanho da letra, Fundo da caixa (0..90%), chips "Contagem antes de gravar" (Sem, 3 s, 5 s), switch "Rolar o texto junto com a gravação", segmented "Orientação" (Em pé / Deitado), button "Mover e redimensionar a caixa", text button "Voltar a caixa para perto da câmera".
  - Câmera: `CameraSettingsPanel`.
- Permissions: request CAMERA and RECORD_AUDIO on entry. Without the camera show an explanation and "Abrir configurações". Without the mic show a small chip "Sem microfone: o vídeo sai sem áudio".
- Camera binding: `engine.loadCapabilities()`, then `resolve(settings, caps)`. Rebind when `bind` changes and the state is not active. Call `applyLive(live)` whenever `live` changes.

### Câmera panel (`CameraSettingsPanel`, `CameraOverlays`)
Sections, each hidden when the capability is missing:
- Filtro: horizontal row of look chips from `Looks.all` (a small swatch tinted by the look's temperature/saturation plus the label), and a "Intensidade" slider (0..100%). When `effectsAvailable` is false or HDR is on, show the row disabled with "Filtros indisponíveis com HDR" or "Filtros indisponíveis neste aparelho".
- Exposição: slider over `exposureRange` showing "+0,7 EV" style labels (index * exposureStepEv). Hidden in manual mode.
- Balanço de branco: chips from `capabilities.whiteBalances`, and a lock switch "Travar cor".
- Manual (ISO e obturador): switch "Exposição manual"; ISO slider over `isoRange` (steps of 50), shutter chips from `SHUTTER_DENOMINATORS` filtered to `shutterRangeNs`, labelled "1/50".
- Luz baixa: switch "Realce em pouca luz" when `lowLightBoost`.
- Vídeo: Resolução chips, Quadros por segundo chips (24/30/60), Qualidade chips (Padrão/Alta/Máxima), switches "Estabilização", "HDR (10-bit)", "Espelhar o vídeo gravado" with subtitle "Fica igual ao que você vê na tela". Disabled while recording, with "Pare a gravação para mudar" shown.
- Tela: switch "Grade" and slider "Luz de tela" (0..100%).
- `CameraOverlays`: thirds grid (1dp white 35%) inside the FIT_CENTER preview rect computed from `previewAspect` (width/height of the recorded frame), and the screen light as a white ring along the screen edges whose width and alpha follow `screenLight`, drawn with a radial falloff inward.

### 4. Revisão (`TakeReviewScreen`)
- Top bar: back, "Gravação salva" when `fresh` else "Take N", subtitle "{script} · Take N · m:ss".
- Media3 `ExoPlayer` + `PlayerView` (AndroidView) in a rounded 9:16 or 16:9 box matching the video, auto-play when `fresh`. Pause on ON_STOP, release on dispose.
- Actions: "Compartilhar" (Text bg pill) and "Salvar na galeria" (SurfaceHigh pill, becomes "Salvo na galeria" with a check and disabled once saved), then "Gravar outro take" and "Apagar e regravar" (DangerText, confirms "Apagar este take e regravar?" in a bottom sheet). Toasts as in the prototype.

## Engineering rules
- Kotlin, Jetpack Compose, Material 3 components restyled with `Faah` colors, `Inter` via the theme, icons via `LucideIcon(Ic.X, ...)`. Touch targets at least 44dp. Icon-only buttons get a pt-BR content description (the smoke test finds controls by these labels: "Gravar", "Parar", "Pausar a gravação", "Continuar a gravação", "Compartilhar").
- State: a state machine or a typed model, never parallel booleans that must stay in sync. Read repositories through `LocalContext.current.app`.
- No comments except a short non-obvious why. No tests. No new dependencies.
- Compile check: `./scripts/gradle.sh :app:compileDebugKotlin` (serialized across workers, may wait for the lock).
