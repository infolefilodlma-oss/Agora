#!/usr/bin/env bash
set -euo pipefail

root=/var/www/friendica
site=https://agora.le-fil.net
source=https://raw.githubusercontent.com/infolefilodlma-oss/Agora/installation-agora/docs
[[ $EUID -eq 0 && -f "$root/home.html" && ! -L "$root/home.html" ]]
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
for file in installation-agora.html agora-logo.png carte-installer-agora.html; do
    curl -fsSL --max-time 25 "$source/$file" -o "$work/$file"
done
curl -fsSL --max-time 25 "$site/home.html?controle-installation=$(date +%s)" -o "$work/home-public.html"
curl -fsSL --max-time 25 "$site/?controle-installation=$(date +%s)" -o "$work/accueil-public.html"
cmp -s "$root/home.html" "$work/home-public.html" || {
    echo 'Arrêt : home.html sur le disque diffère du fichier servi.'
    exit 1
}
python3 - "$work" <<'PY'
from pathlib import Path
import sys
work = Path(sys.argv[1])
home = (work / 'home-public.html').read_bytes().strip()
served = (work / 'accueil-public.html').read_bytes()
assert b'agora-accueil-logo' in home and home in served, 'Accueil actif non confirmé'
assert b'agora-install-card' not in home, 'Carte déjà présente'
page = (work / 'installation-agora.html').read_bytes()
for marker in (b'tab-windows', b'tab-mac', b'tab-android', b'tab-iphone', b'tab-ipad'):
    assert marker in page
assert (work / 'agora-logo.png').read_bytes().startswith(b'\x89PNG\r\n\x1a\n')
PY
for file in installation-agora.html agora-logo.png; do
    [[ ! -e "$root/$file" && ! -L "$root/$file" ]] || {
        echo "Arrêt : fichier de destination déjà présent : $file"
        exit 1
    }
done

install -d -m 0700 /root/backups
backup=$(mktemp -d /root/backups/agora-installation-XXXXXXXX)
cp -a "$root/home.html" "$backup/home.html"
cat > "$backup/rollback.sh" <<'ROLLBACK'
#!/usr/bin/env bash
set -euo pipefail
root=/var/www/friendica
backup=$(dirname "$(realpath "$0")")
cp -a "$backup/home.html" "$root/home.html"
rm -f -- "$root/installation-agora.html" "$root/agora-logo.png"
ROLLBACK
chmod 700 "$backup/rollback.sh"
trap 'bash "$backup/rollback.sh"; rm -rf -- "$work"' EXIT
install -m 0644 "$work/installation-agora.html" "$root/installation-agora.html"
install -m 0644 "$work/agora-logo.png" "$root/agora-logo.png"
cmp -s "$root/home.html" "$backup/home.html"
printf '\n' >> "$root/home.html"
cat "$work/carte-installer-agora.html" >> "$root/home.html"

curl -fsSL --max-time 25 "$site/?controle-installation=$(date +%s)" -o "$work/accueil-apres.html"
curl -fsSL --max-time 25 "$site/installation-agora.html" -o "$work/installation-publique.html"
curl -fsSL --max-time 25 "$site/agora-logo.png" -o "$work/logo-public.png"
grep -Fq 'Retrouvez Agora sur vos appareils' "$work/accueil-apres.html"
grep -Fq 'href="installation-agora.html"' "$work/accueil-apres.html"
cmp -s "$work/installation-agora.html" "$work/installation-publique.html"
cmp -s "$work/agora-logo.png" "$work/logo-public.png"
trap 'rm -rf -- "$work"' EXIT
printf 'Accueil et page des cinq appareils vérifiés. Retour arrière disponible via %s\n' "$backup/rollback.sh"
