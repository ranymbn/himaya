# Himaya : application de sécurité pour livreurs à moto

Projet académique. Application web en **Java 17+ sans aucune dépendance** (serveur HTTP du JDK), à ouvrir directement dans IntelliJ IDEA.

## Ce que fait l'application

| Fonction | Où |
|---|---|
| **QR code sur le casque** : les secours le scannent et voient la fiche médicale d'urgence (groupe sanguin, allergies, contact à appeler) | Livreur : `Mon espace`, carte « Mon QR code casque » |
| **Fiche médicale** modifiable, avec consentements (QR et partage des valeurs de santé au chef) | `Ma fiche médicale` |
| **Jumeau numérique de la moto** : frein avant et arrière, pneus, chaîne, moteur, batterie, huile. Chaque élément passe au vert, orange ou rouge, avec le conseil d'entretien | Livreur et chef |
| **Indicateurs du livreur** : fréquence cardiaque, oxygène, heures sur la route, avec courbe | Livreur et chef |
| **Détection d'accident** avec compte à rebours de 10 s et bouton « Je vais bien, annuler » (évite les fausses alertes) | Livreur |
| **Tableau de bord du chef de flotte** : toutes les motos, état de santé et d'entretien, carte des positions, alertes, bouton « pris en charge » | Chef |
| **Alertes automatiques** : accident, indicateur de santé critique, élément de la moto en état critique | Chef et livreur |
| **Transparence** : le livreur voit l'heure de chaque scan de sa fiche | Livreur |

## Lancer le projet dans IntelliJ IDEA

1. Installer un **JDK 17 ou plus** (IntelliJ propose de le télécharger : `File > Project Structure > SDKs > + > Download JDK`).
2. `File > Open...` puis choisir le dossier `himaya` (celui qui contient `pom.xml`). Accepter « Trust Project » et laisser IntelliJ importer le projet Maven.
   - Si IntelliJ n'importe pas Maven : clic droit sur `pom.xml` puis `Add as Maven Project`.
3. Ouvrir `src/main/java/tn/himaya/Main.java` et cliquer sur la flèche verte à côté de `main`, puis `Run 'Main.main()'`.
4. Ouvrir **http://localhost:8080** dans le navigateur.

Sans Maven ni IntelliJ : `./run.sh` (Linux, macOS) ou `run.bat` (Windows). Il faut `javac` dans le PATH.

### Tester le QR code avec un téléphone

Le téléphone doit être sur **le même Wi-Fi** que l'ordinateur. Au démarrage, la console affiche l'adresse utilisée dans les QR codes. Si elle est fausse (plusieurs cartes réseau), indiquez la bonne dans IntelliJ : `Run > Edit Configurations > Modify options > Add VM options` puis :

```
-Dhimaya.baseUrl=http://192.168.1.20:8080
```

(remplacez par l'adresse IP de votre ordinateur). Sous Windows, autorisez Java dans le pare-feu si le téléphone n'arrive pas à se connecter. Les jetons des QR codes sont enregistrés dans `himaya-data/qr-tokens.properties` : un QR imprimé reste valable après un redémarrage. Pour changer de port : argument `9090` dans la configuration d'exécution.

## Comptes de démonstration

| Rôle | Identifiant | Mot de passe |
|---|---|---|
| Chef de flotte | `chef` | `chef123` |
| Livreurs | `ahmed`, `youssef`, `karim`, `mehdi`, `sami` | `liv123` |

## Scénario de démonstration (5 minutes)

1. Connecté en **ahmed**, montrer le jumeau numérique et le QR code. Scanner le QR avec un téléphone : la fiche d'urgence s'affiche. Revenir sur « Mon espace » : l'heure du scan apparaît.
2. Connecté en **chef** (autre navigateur ou fenêtre privée), ouvrir la flotte : Youssef (frein avant usé) et Karim (chaîne critique) sont signalés.
3. Chef > `Détails` d'un livreur > **Simuler un accident**. Côté livreur, le compte à rebours de 10 s apparaît avec le bouton d'annulation. Sans annulation, l'alerte est confirmée et visible dans la flotte avec la position.
4. **Simuler un malaise** : la fréquence cardiaque monte, l'indicateur devient critique et une alerte santé est créée.
5. **Simuler un frein usé** ou **une surchauffe moteur** : l'élément passe en rouge sur le jumeau numérique, avec le conseil d'entretien.
6. Dans « Ma fiche médicale », décocher le partage : le chef ne voit plus les valeurs, seulement la couleur de l'indicateur.

## Connecter de vrais capteurs (ESP32)

Sans matériel, toutes les mesures sont **simulées**. Un ESP32 peut envoyer ses mesures. Chaque livreur a une clé appareil (affichée dans « Mon espace », par défaut `demo-key-<id>`). Un livreur dont l'appareil envoie des mesures réelles n'est plus simulé pendant 15 s.

```
curl -d "riderId=1&key=demo-key-1&hr=82&spo2=97&brakeFront=41.5&brakeRear=33&tireFront=2.1&tireRear=2.3&chain=27&engine=92&battery=12.6&oil=68&lat=36.4513&lon=10.7357" http://192.168.1.20:8080/api/telemetry
curl -d "riderId=1&key=demo-key-1" http://192.168.1.20:8080/api/accident
```

Tous les champs sont facultatifs. Exemple Arduino (ESP32) :

```cpp
#include <WiFi.h>
#include <HTTPClient.h>
void envoyer(float freinAvant, int bpm) {
  HTTPClient http;
  http.begin("http://192.168.1.20:8080/api/telemetry");
  http.addHeader("Content-Type", "application/x-www-form-urlencoded");
  http.POST("riderId=1&key=demo-key-1&brakeFront=" + String(freinAvant) + "&hr=" + String(bpm));
  http.end();
}
```

Capteurs envisagés : ADXL375 (chocs), MPU6050 (rotation), capteur de fréquence cardiaque et SpO2 de type MAX30102, capteur de température moteur, capteur de pression de pneu, capteur d'usure ou d'épaisseur de plaquette, tension de batterie.

## Organisation du code (MVC)

```
src/main/java/tn/himaya/
  Main.java                  démarrage
  model/                     Rider, Moto, Part, Vitals, Medical, Alert, AppUser, Status
  service/FleetService.java  règles métier : seuils, alertes, simulation, JSON
  web/Server.java            routage HTTP, sessions, API
  web/Pages.java             pages HTML
  util/                      Json, Html (échappement), Passwords
src/main/resources/static/   style.css, app.js (interface), qrcode.js (bibliothèque MIT qrcode-generator)
```

## Limites à connaître (honnêtement)

- **Données simulées** tant qu'aucun capteur réel n'envoie de mesures.
- **Les SMS ne sont pas réellement envoyés** : la console et l'alerte affichent « envoi simulé ». Pour un vrai envoi, brancher une passerelle SMS ou le modem 4G du casque.
- **Pas de base de données** : les modifications de fiche médicale et les alertes sont perdues à l'arrêt (seuls les jetons des QR sont conservés). Étape suivante : H2 ou PostgreSQL.
- **Sécurité de démonstration** : HTTP sans HTTPS, mots de passe de démonstration, clés appareil prévisibles. Avant tout vrai usage : HTTPS, mots de passe uniques, clés aléatoires, base de données chiffrée, conformité à la loi tunisienne sur les données personnelles (loi organique 2004-63).
- **Seuils d'entretien** (par exemple frein à 70 % d'usure) : valeurs de démonstration, à calibrer par modèle de moto.
- **Santé** : les indicateurs sont informatifs et ne constituent pas un dispositif médical.
- Le compte à rebours et les règles d'alerte ne remplacent pas les essais de détection décrits dans le dossier technique.
