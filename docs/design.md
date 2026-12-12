# Design system

The look of Tourbillon Alarm, in one page. The code that carries it: `Tema.kt` (tokens, type, space, theme) and `Componentes.kt`
(the shared components). The mockups are in `docs/design/` (360 x 780 dp). The interface is in English.

## Rules

1. **One column, 24 dp margin.** Text, dividers, fields and buttons all sit in x 24..336, aligned left. Dividers run from 24 to 336, and
   there is none after the last row. The only exceptions: the ringing screen and the celebration, where everything is centered on one axis
   (never two axes on one screen).
2. **Rhythm: 12 / 24 / 48 between blocks.** 12 from a title to its content, 24 between blocks and down to the footer, 48 before a new
   group. Inside a component: 4, 8, 16.
3. **One highlight per screen.** The accent marks today, now or a pending action, and nothing else. One fact never shows in two accents.
4. **State by shape and text, never by color alone.** A check, a border, a word ("Selected", "Needed", "Allowed", "Listening").
5. **No exit by touch while an alarm rings.** The ringing screen and every activity have no stop, snooze, skip or back button; the way out
   is the activity itself.
6. **Icons are vector, never a letter.** No decorative dot, no " · " between texts.
7. **One red.** The accent is also the destructive color ("Delete", "Remove"); there is no second red.
8. **Scrolling:** the app bar gets a 1 dp divider when content passes under it.

## Color (light theme, `Cores`)

| Token | Hex | Use |
|---|---|---|
| `fundo` (bg) | #FFF8F7 | background |
| `superficie` (surface) | #FCEAE7 | hour field, chip, step pop-up, dialog |
| `tinta` (ink) | #231918 | hero, text, hour, "+", switch track |
| `tinta2` (ink-2) | #5B4A47 | support text: row labels, chain, "Move up" |
| `tinta3` (ink-3) | #6F5F5C | state and meta: "Step 2 of 3", off-day letter |
| `destaque` (accent) | #8F2E1D | the one highlight; also destructive actions |
| `sobreDestaque` (on-accent) | #FFFFFF | text and check on accent |
| `certo` (right) | #1B6B3A | only the right word in Repeat |
| `contorno` (outline) | #857371 | field and chip border, off switch, inactive segment |
| `linha` (line) | #E8D9D6 | 1 dp divider, progress track |
| `anel` (ring) | #E4D3D0 | rings of the ringing screen, wave strip |
| `sobreTintaDestaque` | #FFDAD3 | "Undo" on the dark snackbar |
| `chiron` | #245A87 | the other app, inside Tourbillon (the word "Chiron") |

Text contrast is at least 4.5:1 and shapes that carry state at least 3:1 (measured by script). The Game is the only dark shell
(hud #17110F, text #FFF8F7, muted #CDBDB9, track #514B49, outline #8C7B77: `CoresDoHud` in `:jogo`, the app's `CoresDoGame` has hud, text and outline for the buttons over the game) and has no accent but one state color: alert #E0B04A (the crosshair when a monster is in the line of fire and the margin is smaller, so the state also shows by shape).

## Type (Roboto, embedded, `res/font/roboto.ttf`; Apache 2.0)

Nine sizes, weights 300 / 400 / 500 / 700, tabular figures everywhere.

| Style | sp / line | Weight | Where |
|---|---|---|---|
| display | 96 / 104 | Light | hour of the ringing screen; "Leave in" time |
| num | 48 / 56 | Regular | hour in the field; footer number; steps |
| title-l | 32 / 40 | Medium | "All done", "Say STOP", the Repeat phrase |
| time-row | 28 / 32 | Medium | hour of each row |
| title | 22 / 28 | Medium | app bar, dialog title, activity name |
| group | 20 / 28 | Medium | group header (below the app bar) |
| body | 16 / 24 | Regular (Medium on buttons and chips) | row, value, label |
| body-s | 14 / 20 | Regular (Medium for state words) | chain, hint, subtitle |
| day | 12 / 16, +0.5 sp | Medium | MON..SUN (the only caps) |

They sit in the Material 3 slots of `Tipo` (display = `displayLarge`, num = `displayMedium`, title-l = `headlineLarge`, time-row =
`headlineMedium`, title = `titleLarge`, group = `titleMedium`, body = `bodyLarge`, body-s = `bodyMedium`, day = `labelSmall`).

## Space and shape

Margin 24 dp. Between blocks 12 / 24 / 48 (`Espaco.conteudo`, `bloco`, `grupo`); inside a component 4 / 8 / 16 (`minimo`, `pequeno`,
`medio`). Radius 12 (field, full button, dialog, pop-up), 28 (chip) and the circle (day, today, "+"): `Formas` has only those. Touch
targets are 48 dp or more; the one exception is the seven days of the editor (circle 40, target 44 x 48).

## The 8 components

Shared ones live in `Componentes.kt`; the week ruler and the step pop-up belong to one screen each and live with it.

1. **Week ruler** (Main): seven columns of 44 dp, circle 40; under the date a 12 x 3 dash (Tourbillon alarm, ink-2) and a 6 dp dot
   (Chiron reminder, #245A87), one empty slot when a mark is missing. Today: filled accent. Selected: 2 dp ink ring.
2. **Row** (`Linha`): 72 dp, divider 24..336, none after the last. Alarm: hour, label, chain, switch at x=336. Chiron: same
   geometry, second line the word "Chiron" ("Chiron, done" when done) in #245A87, no switch; a tap opens the Chiron. Permission: name and "Needed" (accent) or "Allowed" (ink-2).
   Chain: handle at x=336; open row has the number field and three text buttons ("Move up", "Move down", "Remove").
3. **Chip** (`Chip`): 96 x 48, radius 28, surface with a 1 dp outline. On: 2 dp ink border and a check (and `selected` for the screen reader). Settings > Tests > "Game map" (`LinhaQueAbre`, below "Test game", value in ink-2, with the same arrow as the rows that open a screen, an accepted exception: the value on the line already says it is a choice) opens a `Dialogo` with Random and the five maps as chips, two per row, the current one on; "Cancel" in ink.
4. **Buttons** (`BotaoCheio`, `BotaoDeTexto`): full 312 x 48 (56 on "Done"), accent, the only full button of the screen; text buttons of
   48 dp ("Cancel", "Got it", "Discard"). The editor's "Delete alarm" (with the trash can) is its own button in `TelaDoEditor`.
5. **Switch** (`Interruptor`, Main and Settings › Ring first): on = ink track and a white thumb with a check; off = bg track with a 2 dp outline.
6. **Field** (`Campo`): 1 dp outline, radius 12, surface. Only the hour and the number of an open chain row have an outline; Sound and
   Label are plain rows.
7. **Dialog** (`Dialogo`): surface, radius 12, padding 24, over an ink scrim at 32%; "Delete" in accent, "Cancel" in ink.
8. **Notice strip**: the snackbar (`FaixaDeAviso`: flat ink, 48 dp tall, radius 12, "Undo" in `sobreTintaDestaque`) and the step pop-up (40 dp, radius 12,
   seven segments 4 dp wide and 8..24 dp tall; the shake shows the level it came from as a 1.5 dp outline).

The app bar (`BarraDoApp`) is 56 dp: title in `title`, optional back arrow, actions on the right, and the 1 dp divider while scrolled.

## Screens

Navigation (a plain stack in `MainActivity`, system back works): Main opens the Editor ("+" or a row) and Settings (gear); the Editor
opens Sounds; Settings opens Sounds, AI and Test a chain (the Editor with only the chain). An alarm ringing opens the ringing screen,
then the activities, then the celebration; none of them has a way out by touch.

| Screen | Mockup |
|---|---|
| Main | ![Main](design/01-principal.png) |
| Main, undo after delete | ![Undo](design/02-mais-desfazer.png) |
| Main, another day | ![Another day](design/02-mais-outro-dia.png) |
| Main, empty day | ![Empty day](design/02-mais-vazio.png) |
| Medicine notice | ![Notice](design/09-aviso-remedio.png) |
| Editor, new | ![New](design/03-editor-novo.png) |
| Editor | ![Editor](design/03-editor.png) |
| Editor, days | ![Days](design/03-editor-dias.png) |
| Editor, open chain row | ![Chain](design/03-editor-corrente.png) |
| Editor, end of scroll | ![End](design/03-editor-fim.png) |
| Editor, delete dialog | ![Delete](design/03-editor-excluir.png) |
| Sounds | ![Sounds](design/03-sons.png) |
| Settings | ![Settings](design/04-ajustes.png) |
| Settings, scrolled | ![Scrolled](design/04-ajustes-rolado.png) |
| Settings, Tests | ![Tests](design/04-ajustes-grupo-tests.png) |
| Test a chain | ![Test](design/04-ajustes-teste.png) |
| Ringing | ![Ringing](design/05-alarme-tocando.png) |
| Camera | ![Camera](design/06-camera.png) |
| Repeat | ![Repeat](design/06-repeat.png) |
| Talk | ![Talk](design/06-talk.png) |
| Walk, before the deadline (not in the mockup: the ink-2 text button "Mute waves" / "Turn waves on" under "Sound of waves is playing" keeps the old waves switch) | ![Walk deadline](design/06-walk-prazo.png) |
| Walk (the route card draws the GPS trail, no street map) | ![Walk](design/06-walk.png) |
| Game (landscape, not portrait like the mockup; drawn by the `:jogo` module over the scene, no strip: separate game-hud pills at 85%, radius 12, 16 dp inside, at the top, the kills ("Kills / 31 of 70", or "Step 2 of 3 / 31 of 70 kills" when the chain has more than one step), the compass (a ribbon with the next place or altar), "Health" with its bar (inside a vehicle it reads "Vehicle", with the vehicle's life), and the difficulty pill (Easy, Normal, Hard); at the foot the weapon box (drawing, name, ammo), two "Fire" buttons, "Drive" near a vehicle, and the "Walk" and "Turn" hints, which stay in full-opacity text with a black outline, only the rings at 40%, until the first touch; on opening, the map name is the title on a pill at the axis of the aim for 2 s, then "Now entering <place>" for each new place, in two lines on the same pill; in a test, the dark pill "Back / Cancel test / Next" rests 32 dp above the foot and the cards of the altar stop above it) | ![Game](design/06-game.png) |
| Step pop-up, Camera | ![Camera pop-up](design/07-degrau-camera.png) |
| Step pop-up, beep | ![Beep pop-up](design/07-degrau-bipe.png) |
| Step pop-up, Game | ![Game pop-up](design/07-degrau-game.png) |
| Shake | ![Shake](design/07-sacudir.png) |
| Shake, Game | ![Shake in the Game](design/07-sacudir-game.png) |
| Celebration | ![Celebration](design/08-comemoracao.png) |

The AI screen (three stacked fields: "About you", "Your words", "What the AI remembers"; the note "Saved when you go back." (written on leaving, and 800 ms after the last letter); no Save)
has no mockup here, because the mockup shows the owner's own first name. The Chiron side of the bridge belongs to the Chiron repo.

Known limit of the navigation stack: it lives in `remember`, so rotating the phone or changing the font size reopens on Main (as the editor's unsaved edits already did).
