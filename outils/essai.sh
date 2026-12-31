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
    if sys.argv[1] in a.get('text','') or sys.argv[1] in a.get('content-desc',''):
        x=list(map(int,re.findall(r'\d+',a['bounds']))); print((x[0]+x[2])//2,(x[1]+x[3])//2); break
P
)
  if [ -n "$P" ]; then adb shell input tap $P; else echo "INTROUVABLE: $1" | tee -a $S/essai.txt; fi; sleep 2
}
adb install -r app/build/outputs/apk/release/app-universal-release.apk | tee $S/essai.txt
i=1; for c in "Joseph Mbala:0812345678" "Maman Marie:+243998765432" "Pasteur Emmanuel Kabongo wa Kabongo:0899999999"; do
  adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:
  adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$i --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'${c%%:*}'"
  adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$i --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:'${c##*:}'"
  i=$((i+1)); done
adb logcat -c
adb shell screenrecord --time-limit 9 --size 540x1200 /sdcard/l.mp4 & sleep 1
adb shell am start -n $A/.MainActivity; wait
adb pull /sdcard/l.mp4 $S/lancement.mp4
sleep 4; cap 1_accueil
adb shell input swipe 500 1800 500 500 400; sleep 2; cap 2_accueil
adb shell input swipe 500 1800 500 500 400; sleep 2; cap 3_accueil
adb shell input swipe 500 500 500 2200 200; adb shell input swipe 500 500 500 2200 200; sleep 1
touche "Modifier"; cap 4_editeur
touche "Fond"; cap 5_fond; touche "Fond"
touche "Titre 1"; cap 6_texte
touche "Envoyer"; cap 7_contacts
touche "Utiliser mes contacts"; cap 8_permission
touche "Allow"; sleep 2; cap 9_liste
touche "Modifier le nom de Joseph"; cap 10_nom
adb shell input keyevent KEYCODE_MOVE_END; adb shell input text "%sJunior"; touche "Enregistrer"
touche "Tout cocher"; cap 11_coches
touche "Préparer"; sleep 2; cap 12_envoi
touche "Autre application"; sleep 3; cap 13_partage
adb shell input keyevent BACK; sleep 2; cap 14_retour
touche "Oui, personne"; sleep 2; cap 15_suivant
adb logcat -d -s AndroidRuntime:E > $S/plantages.txt
true
