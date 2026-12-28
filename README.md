# CHAMS VIP

Panel Android (overlay flottant) avec login Firebase et injection de shaders via **Shizuku** (fallback root).

- package : `chams.VIP`
- login : clé vérifiée sur Firebase RTDB (`codigos/<key>` : baneado / fechaCreacion / diasDuracion, + `config/v2` maintenance)
- overlay compact avec deux tables : **VISUAL** et **INFO**

### table VISUAL

**AIM**
- **AIM LEGIT** — toggle
- **FOV** — active un vrai cercle FOV dessiné en overlay (non tactile) centré à l'écran
- **FOV SIZE** — slider 30..260 dp, taille du cercle en temps réel
- **FOV COLOR** — palette 6 couleurs (rouge, violet, vert, cyan, jaune, blanc)
- **ANTI RECORD** — toggle

**VISUAL**
- **ANTENA ROJO** — injecte `antena_rojo` (shader rouge réel) + `fileinfo_mod`
- **ANTENA MORADA** — injecte `antena_morada` (shader violet réel) + `fileinfo_mod`
- **SKING ALOK** — injecte `sking_alok` dans `optionalavatarres/gameassetbundles`
- rojo et morada sont exclusifs ; désactiver restaure les originaux (`fileinfo_orig`, `customeffectOri`, `sking_orig`)

### table INFO
- key, seller, expira, device, shizuku, root, antena, armas
- boutons **AUTORIZAR SHIZUKU** et **RESTAURAR**

### header
- logo + titre, musique phonk on/off (`♪`)
- `—` minimise le panel en bulle flottante (tap pour restaurer, glisser pour déplacer)
- `✕` ferme le panel

## assets réels (depuis `/storage/emulated/0/CHAMS VIP/asset/`)

| asset | destination |
|---|---|
| `antena_rojo` | `.../gameassetbundles/shaders.aAAwqINVg4UjewnSTrS0QWMxEE8~3D` |
| `antena_morada` | `.../gameassetbundles/shaders.aAAwqINVg4UjewnSTrS0QWMxEE8~3D` |
| `fileinfo_mod` | `.../Optional/android/fileinfo` |
| `sking_alok` | `.../optionalavatarres/gameassetbundles/optionalab_avatar_66.~2FgZGUNE8yrNe5kuEQXPUJLuAIXs~3D` |
| `sking_orig` (off) | même chemin avatar |
| `fileinfo_orig` + `customeffectOri` (off antena) | `fileinfo` + `shaders.aAAwqINVg4UjewnSTrS0QWMxEE8~3D` |

les bytes passent sur stdin de `cat > fichier` via le process Shizuku (ou `su`), puis `chmod 644`.

## Build

```sh
bash build.sh        # aapt2 + javac + d8 + apksigner -> CHAMSVIP.apk
```

outils requis : `aapt2`, `d8`, `apksigner`, `javac`, `keytool`, un `android.jar` (variable `ANDROID_JAR`, défaut `$TMPDIR/opencode/android28.jar`).
libs : `libs/classes.jar` (dev.rikka.shizuku:api + aidl + shared 13.1.5), `libs/provider.jar` (dev.rikka.shizuku:provider:13.1.5).
