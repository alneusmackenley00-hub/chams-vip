# CHAMS VIP

Panel Android (overlay flottant) avec login Firebase et injection de shaders via **Shizuku**.

- package : `chams.VIP`
- login : clé vérifiée sur Firebase RTDB (`codigos/<key>` : baneado / fechaCreacion / diasDuracion, + `config/v2` maintenance)
- overlay compact 3 toggles :
  - **AIM** — toggle AIM LEGIT (visuel pour l'instant)
  - **VISUAL** — injecte/restaure les shaders Free Fire via Shizuku
  - **INFO** — affiche l'état (Shizuku, clé, injection)
- header déplaçable, `—` minimiser, `✕` fermer

## Ce que fait VISUAL

copie via `sh -c` exécuté par Shizuku :

| source (assets) | destination |
|---|---|
| `fileinfo_mod` | `.../Optional/android/fileinfo` |
| `holo_antena` (shaders.Dylan~OFCC~3D) | `.../gameassetbundles/shaders.Dylan~OFCC~3D` |
| `holo_armas` (shaders_solo_arma_8SK_ANTENA ARM.Dylan~OFCC~3D) | `.../gameassetbundles/shaders_solo_arma_8SK_ANTENA ARM.Dylan~OFCC~3D` |

extinction : restaure `fileinfo_orig` + `customeffectOri` → `shaders.aAAwqINVg4UjewnSTrS0QWMxEE8~3D` et supprime les fichiers moddés.

## Build

```sh
bash build.sh        # aapt2 + javac + d8 + apksigner -> CHAMSVIP.apk
```

outils requis : `aapt2`, `d8`, `apksigner`, `javac`, `keytool`, un `android.jar` (variable `ANDROID_JAR`, défaut `$TMPDIR/opencode/android28.jar`).
libs : `libs/classes.jar` (dev.rikka.shizuku:api:13.1.5), `libs/provider.jar` (dev.rikka.shizuku:provider:13.1.5).

## Shizuku

1. démarrer Shizuku (root ou débogage sans fil)
2. lancer l'app, se connecter avec une clé
3. au premier toggle VISUAL → autoriser CHAMS VIP dans Shizuku
