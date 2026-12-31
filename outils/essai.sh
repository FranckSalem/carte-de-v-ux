#!/bin/bash
# Parcours de l'application sur émulateur, avec captures d'écran.
S=sortie/captures; mkdir -p $S
A=cd.merom.wish
cap() { adb exec-out screencap -p > $S/$1.png; }
touche() { # touche l'élément dont le texte ou la description contient $1
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1
  P=$(python3 - "$1" <<'P'
import re,sys
t=open('/tmp/u.xml',encoding='utf8').read()
for n in re.findall(r'<node [^>]*>',t):
    a=dict(re.findall(r'([\w-]+)="([^"]*)"',n))
    m=sys.argv[1]; v=(a.get('text',''),a.get('content-desc',''))
    if (m[1:] in v) if m[0]=='=' else any(m in q for q in v):
        x=list(map(int,re.findall(r'\d+',a['bounds']))); print((x[0]+x[2])//2,(x[1]+x[3])//2); break
P
)
  if [ -n "$P" ]; then adb shell input tap $P; else echo "INTROUVABLE: $1" | tee -a $S/essai.txt; fi; sleep 2
}
adb shell settings put global hide_error_dialogs 1
adb install -r app/build/outputs/apk/release/app-universal-release.apk | tee $S/essai.txt
i=1; for c in "Joseph Mbala:0812345678" "Maman Marie:+243998765432" "Pasteur Emmanuel Kabongo wa Kabongo:0899999999"; do
  adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:
  adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$i --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'${c%%:*}'"
  adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$i --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:'${c##*:}'"
  i=$((i+1)); done
pip install -q --break-system-packages scikit-image pillow 2>/dev/null || pip install -q scikit-image pillow
python3 -c "import skimage.data,PIL.Image as I; I.fromarray(skimage.data.astronaut()).save('/tmp/personne.jpg')"
adb push /tmp/personne.jpg /sdcard/Pictures/personne.jpg
adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null
adb logcat -c
adb shell am start -W -n $A/.MainActivity; sleep 25; cap 1_accueil
adb shell am force-stop $A
adb shell screenrecord --time-limit 30 --size 540x1200 /sdcard/l.mp4 & sleep 1
adb shell am start -n $A/.MainActivity; wait; sleep 3
adb pull /sdcard/l.mp4 $S/lancement.mp4
adb shell input swipe 500 1800 500 500 400; adb shell input swipe 500 1800 500 500 400; adb shell input swipe 500 1800 500 500 400; sleep 2; cap 3_accueil
adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb pull /sdcard/u.xml $S/accueil.xml >/dev/null
P=$(python3 - <<'P'
import re
b=[m for m in re.findall(r'text="Modifier"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',open('sortie/captures/accueil.xml',encoding='utf8').read())]
x=list(map(int,b[-1])); print((x[0]+x[2])//2,(x[1]+x[3])//2)
P
); adb shell input tap $P; sleep 3; cap 4_editeur
adb shell input tap 780 1050; sleep 4; cap 5_photo
adb shell input tap 180 1590; sleep 4; cap 5b_photo
touche "=Enlever le fond"; sleep 10; cap 6_photo
adb shell input tap 420 850; sleep 2; cap 7_texte
adb shell input swipe 420 850 420 1050 600; sleep 2; cap 7b_deplace
touche "Annuler la derni"; adb shell input keyevent BACK; sleep 1; touche "=Fond"; cap 8_fond
touche "=Envoyer"; touche "Utiliser mes contacts"; touche "=Allow"; sleep 3; cap 9_liste
touche "Modifier le nom de Joseph"
adb shell input tap 540 1150; adb shell input keyevent KEYCODE_MOVE_END; adb shell input text "%sJunior"; sleep 1; cap 10_nom; touche "=Enregistrer"
touche "=Tout cocher"; cap 11_coches
touche "Préparer"; sleep 3; cap 12_envoi
touche "Autre application"; sleep 4; cap 13_partage
adb shell input keyevent BACK; sleep 2; cap 14_retour
touche "Oui, personne"; sleep 3; cap 15_suivant
adb logcat -d | grep -E "FATAL EXCEPTION|ANR in|cd.merom.wish.*Exception" > $S/plantages.txt
true
