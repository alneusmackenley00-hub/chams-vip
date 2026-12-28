# CHAMS VIP

Panel Android (overlay flottant) avec login Firebase et injection de shaders via **Shizuku** (fallback root).

- package : `chams.VIP`
- login : clé vérifiée sur Firebase RTDB (`codigos/<key>` : baneado / fechaCreacion / diasDuracion, + `config/v2` maintenance)
- overlay compact avec deux tables :

### table VISUAL
- **AIM** — toggle AIM LEGIT
- **HOLO ANTENA** — injecte/restaure les shaders antena
- **HOLO ARMAS** — injecte/restaure le shader arma
- **INFO** — ouvre la table info

### table INFO
- key, seller, expiration, device
- état Shizuku / root
- état ANTENA / ARMAS
- boutons **AUTORIZAR SHIZUKU** et **RESTAURAR**

### header
- logo + titre, musique phonk on/off (`♪`)
- `—` minimise le panel en bulle flottante (tap pour restaurer, glisser pour déplacer)
- `✕` ferme le panel

## Ce qui est injecté

copie via le shell Shizuku (ou root), les bytes sont envoyés sur stdin de `cat > fichier` donc aucune dépendance au cache externe :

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
libs : `libs/classes.jar` (dev.rikka.shizuku:api + aidl + shared 13.1.5), `libs/provider.jar` (dev.rikka.shizuku:provider:13.1.5).

## Shizuku

1. installer et démarrer Shizuku (root ou débogage sans fil)
2. lancer l'app, se connecter avec une clé
3. sur le panel : activer HOLO ANTENA / HOLO ARMAS ou appuyer sur AUTORIZAR SHIZUKU
4. accepter la demande d'autorisation Shizuku → injection automatique
