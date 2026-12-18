package tn.himaya.web;

import tn.himaya.model.AppUser;
import tn.himaya.model.Medical;
import tn.himaya.model.Rider;

import static tn.himaya.util.Html.esc;

/** Génération des pages HTML (vue du modèle MVC). Les données dynamiques passent par esc(). */
public final class Pages {
    private Pages() {}

    private static final String TWIN = """
            <svg id="twin" viewBox="0 0 520 290" role="img" aria-label="Jumeau numérique de la moto">
              <g class="moto-body">
                <circle cx="110" cy="200" r="58" class="wheel"/><circle cx="110" cy="200" r="42" class="rim"/>
                <circle cx="410" cy="200" r="58" class="wheel"/><circle cx="410" cy="200" r="42" class="rim"/>
                <line x1="110" y1="200" x2="230" y2="205"/>
                <polyline points="230,205 215,140 335,140 372,205"/>
                <line x1="410" y1="200" x2="372" y2="92"/>
                <line x1="372" y1="92" x2="342" y2="80"/><line x1="372" y1="92" x2="398" y2="86"/>
                <rect x="150" y="116" width="135" height="20" rx="9" class="seat"/>
                <rect x="225" y="160" width="95" height="60" rx="6" class="engine"/>
                <polyline points="232,224 160,234 122,228"/>
              </g>
              <g class="markers">
                <circle class="part ok" data-part="brakeFront" cx="410" cy="200" r="13"><title>Frein avant</title></circle>
                <circle class="part ok" data-part="brakeRear" cx="110" cy="200" r="13"><title>Frein arrière</title></circle>
                <circle class="part ok" data-part="tireFront" cx="462" cy="172" r="11"><title>Pneu avant</title></circle>
                <circle class="part ok" data-part="tireRear" cx="58" cy="172" r="11"><title>Pneu arrière</title></circle>
                <circle class="part ok" data-part="chain" cx="170" cy="203" r="11"><title>Chaîne</title></circle>
                <circle class="part ok" data-part="engine" cx="262" cy="186" r="13"><title>Moteur</title></circle>
                <circle class="part ok" data-part="oil" cx="302" cy="206" r="9"><title>Huile</title></circle>
                <circle class="part ok" data-part="battery" cx="252" cy="150" r="10"><title>Batterie</title></circle>
              </g>
            </svg>
            """;

    private static String layout(String title, AppUser user, String csrf, String bodyAttrs, String content, boolean scripts) {
        StringBuilder nav = new StringBuilder();
        if (user != null) {
            if (user.role == AppUser.Role.CHEF) {
                nav.append("<a href=\"/chef\">Flotte</a>");
            } else {
                nav.append("<a href=\"/rider\">Mon espace</a><a href=\"/rider/medical\">Ma fiche médicale</a>");
            }
            nav.append("<form method=\"post\" action=\"/logout\" class=\"inline\"><input type=\"hidden\" name=\"csrf\" value=\"")
                    .append(esc(csrf)).append("\"><button class=\"link\" type=\"submit\">Déconnexion (")
                    .append(esc(user.username)).append(")</button></form>");
        }
        return "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<meta name=\"robots\" content=\"noindex\"><title>" + esc(title) + " | Himaya</title>"
                + "<link rel=\"stylesheet\" href=\"/static/style.css\"></head><body " + bodyAttrs + ">"
                + "<header class=\"top\"><a class=\"brand\" href=\"/\">Himaya</a><nav>" + nav + "</nav></header>"
                + "<main>" + content + "</main>"
                + "<footer>Himaya, projet académique. Les indicateurs de santé sont informatifs et ne remplacent pas un avis médical.</footer>"
                + (scripts ? "<script src=\"/static/qrcode.js\"></script><script src=\"/static/app.js\"></script>" : "")
                + "</body></html>";
    }

    public static String login(String error) {
        String c = "<section class=\"card narrow\"><h1>Connexion</h1>"
                + (error == null ? "" : "<p class=\"error\">" + esc(error) + "</p>")
                + "<form method=\"post\" action=\"/login\">"
                + "<label>Identifiant<input name=\"username\" autocomplete=\"username\" required maxlength=\"40\"></label>"
                + "<label>Mot de passe<input name=\"password\" type=\"password\" autocomplete=\"current-password\" required maxlength=\"80\"></label>"
                + "<button type=\"submit\">Se connecter</button></form>"
                + "<p class=\"hint\">Comptes de démonstration : chef / chef123 ; livreurs : ahmed, youssef, karim, mehdi, sami / liv123.</p></section>";
        return layout("Connexion", null, "", "data-page=\"login\"", c, false);
    }

    public static String riderPage(AppUser u, String csrf, Rider r) {
        String c = "<h1>Bonjour " + esc(r.name) + "</h1><div id=\"banner\"></div><div class=\"grid\">"
                + "<section class=\"card\"><h2>Mes indicateurs</h2><div class=\"metrics\">"
                + "<div class=\"metric\"><span class=\"label\">Fréquence cardiaque</span><span class=\"value\"><b id=\"hr\">--</b> bpm</span></div>"
                + "<div class=\"metric\"><span class=\"label\">Oxygène (SpO2)</span><span class=\"value\"><b id=\"spo2\">--</b> %</span></div>"
                + "<div class=\"metric\"><span class=\"label\">Heures sur la route</span><span class=\"value\"><b id=\"hours\">--</b> h</span></div></div>"
                + "<p><span id=\"vstatus\" class=\"badge ok\">--</span> <span id=\"vreason\" class=\"hint\"></span></p>"
                + "<svg id=\"spark\" viewBox=\"0 0 240 60\" preserveAspectRatio=\"none\"><polyline id=\"sparkline\" points=\"\"/></svg>"
                + "<p class=\"hint\">Indicateurs informatifs, Himaya n'est pas un dispositif médical.</p></section>"
                + "<section class=\"card wide\"><h2>Jumeau numérique de ma moto</h2><p class=\"hint\" id=\"motoLine\"></p>"
                + "<div class=\"twin\">" + TWIN + "</div><ul id=\"parts\" class=\"parts\"></ul></section>"
                + "<section class=\"card\" id=\"qrCard\"><h2>Mon QR code casque</h2>"
                + "<div id=\"qrPrint\"><div id=\"qr\" class=\"qr\"></div><p id=\"qrName\" class=\"qrname\"></p></div>"
                + "<p class=\"hint\">Collé sur le casque : les secours le scannent pour voir ma fiche médicale d'urgence.</p>"
                + "<p id=\"qrUrl\" class=\"hint mono\"></p>"
                + "<div class=\"row\"><button type=\"button\" id=\"printQr\">Imprimer</button><a class=\"btn\" href=\"/rider/medical\">Modifier ma fiche</a></div>"
                + "<h3>Dernières consultations de ma fiche</h3><ul id=\"scans\" class=\"plain\"></ul></section>"
                + "<section class=\"card wide\"><h2>Connecter mes capteurs réels (ESP32)</h2>"
                + "<p class=\"hint\">Sans matériel, les données sont simulées. Un ESP32 peut envoyer ses mesures par HTTP : voir le README.</p>"
                + "<p class=\"mono\">POST <span id=\"devUrl\"></span>/api/telemetry</p>"
                + "<p class=\"mono\">riderId=" + r.id + "&amp;key=<span id=\"devKey\"></span>&amp;hr=82&amp;brakeFront=40&amp;tireFront=2.1</p>"
                + "<p class=\"hint\">Cette clé est personnelle : ne la partagez pas.</p></section>"
                + "<section class=\"card wide\"><h2>Mes alertes</h2><ul id=\"alerts\" class=\"alerts\"></ul></section></div>";
        return layout("Mon espace", u, csrf, "data-page=\"rider\" data-rider=\"" + r.id + "\"", c, true);
    }

    public static String chefPage(AppUser u, String csrf) {
        String c = "<h1>Flotte</h1><div id=\"banner\"></div><div id=\"summary\" class=\"summary\"></div>"
                + "<div class=\"grid\"><section class=\"card wide\"><h2>Livreurs et motos</h2><div class=\"scroll\"><table id=\"fleetTable\"><thead><tr>"
                + "<th>Livreur</th><th>Moto</th><th>Santé</th><th>Entretien</th><th>Dernier signal</th><th></th></tr></thead><tbody></tbody></table></div></section>"
                + "<section class=\"card\"><h2>Carte (positions)</h2><svg id=\"map\" viewBox=\"0 0 400 260\"></svg></section>"
                + "<section class=\"card wide\"><h2>Alertes</h2><ul id=\"alerts\" class=\"alerts\"></ul></section></div>";
        return layout("Flotte", u, csrf, "data-page=\"fleet\" data-csrf=\"" + esc(csrf) + "\"", c, true);
    }

    public static String chefRiderPage(AppUser u, String csrf, Rider r) {
        String c = "<p><a href=\"/chef\">&larr; Retour à la flotte</a></p><h1>" + esc(r.name) + "</h1><div id=\"banner\"></div><div class=\"grid\">"
                + "<section class=\"card\"><h2>Indicateurs de santé</h2><div class=\"metrics\">"
                + "<div class=\"metric\"><span class=\"label\">Fréquence cardiaque</span><span class=\"value\"><b id=\"hr\">--</b> bpm</span></div>"
                + "<div class=\"metric\"><span class=\"label\">Oxygène (SpO2)</span><span class=\"value\"><b id=\"spo2\">--</b> %</span></div>"
                + "<div class=\"metric\"><span class=\"label\">Heures sur la route</span><span class=\"value\"><b id=\"hours\">--</b> h</span></div></div>"
                + "<p><span id=\"vstatus\" class=\"badge ok\">--</span> <span id=\"vreason\" class=\"hint\"></span></p>"
                + "<svg id=\"spark\" viewBox=\"0 0 240 60\" preserveAspectRatio=\"none\"><polyline id=\"sparkline\" points=\"\"/></svg>"
                + "<p class=\"hint\" id=\"sharedNote\"></p></section>"
                + "<section class=\"card wide\"><h2>Jumeau numérique de la moto</h2><p class=\"hint\" id=\"motoLine\"></p>"
                + "<div class=\"twin\">" + TWIN + "</div><ul id=\"parts\" class=\"parts\"></ul></section>"
                + "<section class=\"card\"><h2>Démonstration</h2><p class=\"hint\">Simuler un événement sans matériel.</p><div class=\"col\">"
                + "<button type=\"button\" data-demo=\"accident\">Simuler un accident</button>"
                + "<button type=\"button\" data-demo=\"health\">Simuler un malaise (fréquence cardiaque)</button>"
                + "<button type=\"button\" data-demo=\"brake\">Simuler un frein usé</button>"
                + "<button type=\"button\" data-demo=\"engine\">Simuler une surchauffe moteur</button>"
                + "<button type=\"button\" class=\"secondary\" data-demo=\"reset\">Tout remettre à zéro</button></div></section>"
                + "<section class=\"card wide\"><h2>Alertes</h2><ul id=\"alerts\" class=\"alerts\"></ul></section></div>";
        return layout(r.name, u, csrf, "data-page=\"chefRider\" data-rider=\"" + r.id + "\" data-csrf=\"" + esc(csrf) + "\"", c, true);
    }

    public static String medicalForm(AppUser u, String csrf, Rider r, String message) {
        Medical m = r.medical;
        String c = "<h1>Ma fiche médicale d'urgence</h1><section class=\"card narrow\">"
                + (message == null ? "" : "<p class=\"ok-msg\">" + esc(message) + "</p>")
                + "<p class=\"hint\">Ces informations s'affichent aux secours quand ils scannent le QR code de mon casque. Je ne renseigne que l'essentiel.</p>"
                + "<form method=\"post\" action=\"/rider/medical\"><input type=\"hidden\" name=\"csrf\" value=\"" + esc(csrf) + "\">"
                + field("Groupe sanguin", "bloodGroup", m.bloodGroup, "O+, A-, AB+...")
                + field("Allergies", "allergies", m.allergies, "Pénicilline, latex...")
                + field("Maladies ou conditions importantes", "conditions", m.conditions, "Diabète, asthme...")
                + field("Médicaments", "medications", m.medications, "Insuline...")
                + field("Contact d'urgence (nom)", "emergencyName", m.emergencyName, "")
                + field("Contact d'urgence (téléphone)", "emergencyPhone", m.emergencyPhone, "+216 ...")
                + "<label class=\"check\"><input type=\"checkbox\" name=\"consentQr\" value=\"1\"" + (r.consentQr ? " checked" : "")
                + "> J'autorise l'affichage de cette fiche quand mon QR code est scanné.</label>"
                + "<label class=\"check\"><input type=\"checkbox\" name=\"consentFleet\" value=\"1\"" + (r.consentFleetHealth ? " checked" : "")
                + "> J'autorise mon chef de flotte à voir mes valeurs de santé (sinon il ne voit qu'un indicateur de couleur).</label>"
                + "<button type=\"submit\">Enregistrer</button></form></section>";
        return layout("Fiche médicale", u, csrf, "data-page=\"medical\"", c, false);
    }

    private static String field(String label, String name, String value, String placeholder) {
        return "<label>" + esc(label) + "<input name=\"" + name + "\" value=\"" + esc(value) + "\" maxlength=\"120\" placeholder=\""
                + esc(placeholder) + "\"></label>";
    }

    public static String emergency(Rider r) {
        StringBuilder b = new StringBuilder();
        b.append("<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .append("<meta name=\"robots\" content=\"noindex,nofollow\"><meta name=\"referrer\" content=\"no-referrer\">")
                .append("<title>Fiche médicale d'urgence</title><link rel=\"stylesheet\" href=\"/static/style.css\"></head><body class=\"emergency\"><main>");
        if (r == null || !r.consentQr) {
            b.append("<section class=\"card narrow\"><h1>Fiche indisponible</h1><p>Cette fiche n'existe pas ou le livreur n'a pas autorisé son affichage. "
                    + "En cas d'urgence, appelez le 190 (SAMU) ou le 198 (protection civile).</p></section>");
        } else {
            Medical m = r.medical;
            b.append("<section class=\"card narrow\"><p class=\"tag\">FICHE MÉDICALE D'URGENCE</p><h1>").append(esc(r.name)).append("</h1>")
                    .append("<div class=\"blood\"><span>Groupe sanguin</span><b>").append(esc(orDash(m.bloodGroup))).append("</b></div>")
                    .append(row("Allergies", m.allergies)).append(row("Conditions importantes", m.conditions)).append(row("Médicaments", m.medications))
                    .append("<h2>Contact d'urgence</h2><p><b>").append(esc(orDash(m.emergencyName))).append("</b></p>");
            if (m.emergencyPhone != null && m.emergencyPhone.matches("[0-9+ ]{6,20}")) {
                b.append("<p><a class=\"btn big\" href=\"tel:").append(esc(m.emergencyPhone.replace(" ", ""))).append("\">Appeler ")
                        .append(esc(m.emergencyPhone)).append("</a></p>");
            }
            b.append("<p class=\"hint\">Urgences en Tunisie : SAMU 190, protection civile 198. Cette consultation est enregistrée et visible par le livreur.</p></section>");
        }
        b.append("</main></body></html>");
        return b.toString();
    }

    private static String orDash(String s) {
        return s == null || s.isBlank() ? "Non renseigné" : s;
    }

    private static String row(String label, String value) {
        return "<div class=\"erow\"><span>" + esc(label) + "</span><b>" + esc(orDash(value)) + "</b></div>";
    }

    public static String notFound() {
        return layout("Introuvable", null, "", "data-page=\"404\"", "<section class=\"card narrow\"><h1>Page introuvable</h1><p><a href=\"/\">Retour à l'accueil</a></p></section>", false);
    }
}
