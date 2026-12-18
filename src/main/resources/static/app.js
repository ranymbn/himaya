(function () {
  'use strict';

  var page = document.body.dataset.page;
  var riderId = document.body.dataset.rider;
  var csrf = document.body.dataset.csrf || '';
  var LABEL = { ok: 'OK', warn: 'À surveiller', crit: 'Critique' };
  var TYPE = { ACCIDENT: 'Accident', HEALTH: 'Santé', MAINTENANCE: 'Entretien' };
  var STATE = { PENDING: 'En attente', CONFIRMED: 'Confirmée', CANCELLED: 'Annulée', RESOLVED: 'Résolue' };
  var lastQr = null;

  function $(id) { return document.getElementById(id); }

  function el(tag, cls, text) {
    var e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text !== undefined && text !== null) e.textContent = text;
    return e;
  }

  function api(url, opts) {
    opts = opts || {};
    opts.credentials = 'same-origin';
    opts.headers = Object.assign({ 'X-Requested-With': 'himaya' }, opts.headers || {});
    return fetch(url, opts).then(function (r) {
      if (r.status === 401) { location.href = '/login'; throw new Error('non connecté'); }
      return r.json();
    });
  }

  function post(url, data) {
    return api(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams(data).toString()
    });
  }

  function badge(status) {
    return el('span', 'badge ' + status, LABEL[status] || status);
  }

  function ago(sec) {
    if (sec < 5) return 'à l\'instant';
    if (sec < 90) return 'il y a ' + sec + ' s';
    return 'il y a ' + Math.round(sec / 60) + ' min';
  }

  function partValue(p) {
    var digits = (p.unit === 'bar' || p.unit === 'V') ? 2 : 1;
    return p.value.toFixed(digits) + ' ' + p.unit;
  }

  // ------------------------------------------------------------ rendu commun

  function renderVitals(d) {
    var v = d.vitals;
    $('hr').textContent = v.shared ? v.hr : '--';
    $('spo2').textContent = v.shared ? v.spo2 : '--';
    $('hours').textContent = v.shared ? v.hours.toFixed(1) : '--';
    var s = $('vstatus');
    s.className = 'badge ' + v.status;
    s.textContent = LABEL[v.status];
    $('vreason').textContent = v.reason || '';
    var pts = '';
    if (v.shared && v.history && v.history.length > 1) {
      var n = v.history.length;
      pts = v.history.map(function (val, i) {
        var x = (i / (n - 1)) * 240;
        var y = 56 - Math.max(0, Math.min(1, (val - 30) / 170)) * 52;
        return x.toFixed(1) + ',' + y.toFixed(1);
      }).join(' ');
    }
    $('sparkline').setAttribute('points', pts);
    var note = $('sharedNote');
    if (note) note.textContent = v.shared ? '' : 'Le livreur n\'a pas autorisé le partage de ses valeurs : seul l\'indicateur est visible.';
  }

  function renderParts(d) {
    $('motoLine').textContent = d.model + ' · ' + d.plate + ' · ' + d.km.toLocaleString('fr-FR') + ' km · '
      + (d.live ? 'capteurs réels connectés' : 'données simulées');
    var rank = { crit: 0, warn: 1, ok: 2 };
    var parts = d.parts.slice().sort(function (a, b) { return rank[a.status] - rank[b.status]; });
    var ul = $('parts');
    ul.textContent = '';
    parts.forEach(function (p) {
      var li = el('li', 'part-item ' + p.status);
      var head = el('div', 'part-head');
      head.appendChild(el('strong', null, p.label));
      head.appendChild(el('span', 'val', partValue(p)));
      head.appendChild(badge(p.status));
      li.appendChild(head);
      if (p.advice) li.appendChild(el('p', 'advice', p.advice));
      ul.appendChild(li);
    });
    var marks = document.querySelectorAll('#twin [data-part]');
    Array.prototype.forEach.call(marks, function (m) {
      var p = d.parts.filter(function (x) { return x.id === m.getAttribute('data-part'); })[0];
      if (p) m.setAttribute('class', 'part ' + p.status);
    });
  }

  function renderAlertList(alerts, isChef) {
    var ul = $('alerts');
    ul.textContent = '';
    if (!alerts.length) { ul.appendChild(el('li', 'empty', 'Aucune alerte.')); return; }
    alerts.forEach(function (a) {
      var open = a.state === 'PENDING' || a.state === 'CONFIRMED';
      var li = el('li', 'alert ' + a.state.toLowerCase() + (a.type === 'ACCIDENT' ? ' accident' : ''));
      var head = el('div', 'alert-head');
      head.appendChild(el('strong', null, TYPE[a.type] + (isChef && a.riderName ? ' : ' + a.riderName : '')));
      head.appendChild(el('span', 'state', STATE[a.state] + (a.state === 'PENDING' ? ' (' + a.pendingSec + ' s)' : '')));
      head.appendChild(el('span', 'time', a.time));
      li.appendChild(head);
      li.appendChild(el('p', null, a.message));
      if (a.log) li.appendChild(el('p', 'hint', a.log));
      var row = el('div', 'row');
      var map = el('a', 'btn small', 'Voir la position');
      map.href = a.mapUrl; map.target = '_blank'; map.rel = 'noopener noreferrer';
      row.appendChild(map);
      if (isChef && open) {
        var b = el('button', 'small', 'Marquer comme pris en charge');
        b.type = 'button';
        b.addEventListener('click', function () {
          post('/api/alert/resolve', { alertId: a.id }).then(refresh);
        });
        row.appendChild(b);
      }
      li.appendChild(row);
      ul.appendChild(li);
    });
  }

  function renderRiderBanner(d, isChef) {
    var box = $('banner');
    box.textContent = '';
    d.alerts.forEach(function (a) {
      if (a.type !== 'ACCIDENT' || (a.state !== 'PENDING' && a.state !== 'CONFIRMED')) return;
      var b = el('div', 'banner crit');
      if (a.state === 'PENDING') {
        b.appendChild(el('strong', null, 'Choc détecté. Alerte dans ' + a.pendingSec + ' s.'));
        if (!isChef) {
          var btn = el('button', null, 'Je vais bien, annuler l\'alerte');
          btn.type = 'button';
          btn.addEventListener('click', function () {
            post('/api/accident/cancel', { alertId: a.id }).then(refresh);
          });
          b.appendChild(btn);
        }
      } else {
        b.appendChild(el('strong', null, 'Alerte accident envoyée aux secours et à la flotte.'));
      }
      box.appendChild(b);
    });
  }

  function renderQr(d) {
    var box = $('qr');
    if (!d.consentQr) {
      box.textContent = 'QR code désactivé. Activez-le dans ma fiche médicale.';
      $('qrUrl').textContent = '';
      lastQr = null;
    } else if (lastQr !== d.emergencyUrl) {
      lastQr = d.emergencyUrl;
      var q = qrcode(0, 'M');
      q.addData(d.emergencyUrl);
      q.make();
      box.innerHTML = q.createSvgTag({ cellSize: 6, margin: 2, scalable: true });
      $('qrUrl').textContent = d.emergencyUrl;
    }
    $('devKey').textContent = d.deviceKey;
    $('devUrl').textContent = d.emergencyUrl.replace(/\/emergency\/.*$/, '');
    $('qrName').textContent = d.name + ' · en cas d\'urgence, scanner';
    var ul = $('scans');
    ul.textContent = '';
    if (!d.scans.length) ul.appendChild(el('li', 'empty', 'Aucune consultation.'));
    d.scans.forEach(function (t) { ul.appendChild(el('li', null, 'Fiche consultée à ' + t)); });
  }

  // ------------------------------------------------------------ pages

  function loadRider() {
    return api('/api/rider/' + riderId).then(function (d) {
      var isChef = page === 'chefRider';
      renderVitals(d);
      renderParts(d);
      renderRiderBanner(d, isChef);
      renderAlertList(d.alerts, isChef);
      if (!isChef) renderQr(d);
    });
  }

  var SVGNS = 'http://www.w3.org/2000/svg';

  function loadFleet() {
    return api('/api/fleet').then(function (d) {
      // résumé
      var sum = $('summary');
      sum.textContent = '';
      [['Livreurs', d.total, 'ok'], ['En alerte', d.critical, d.critical ? 'crit' : 'ok'],
       ['À surveiller', d.warning, d.warning ? 'warn' : 'ok'], ['Alertes ouvertes', d.openAlerts, d.openAlerts ? 'crit' : 'ok']
      ].forEach(function (t) {
        var c = el('div', 'tile ' + t[2]);
        c.appendChild(el('b', null, String(t[1])));
        c.appendChild(el('span', null, t[0]));
        sum.appendChild(c);
      });
      // bannière
      var box = $('banner');
      box.textContent = '';
      d.alerts.forEach(function (a) {
        if ((a.type === 'ACCIDENT' || a.type === 'HEALTH') && (a.state === 'PENDING' || a.state === 'CONFIRMED')) {
          var b = el('div', 'banner crit');
          b.appendChild(el('strong', null, TYPE[a.type] + ' : ' + a.riderName));
          b.appendChild(el('span', null, ' ' + a.message));
          var link = el('a', 'btn small', 'Ouvrir');
          link.href = '/chef/rider/' + a.riderId;
          b.appendChild(link);
          box.appendChild(b);
        }
      });
      // tableau
      var tb = document.querySelector('#fleetTable tbody');
      tb.textContent = '';
      d.riders.forEach(function (r) {
        var tr = el('tr', 'row-' + r.status);
        tr.appendChild(el('td', null, r.name));
        tr.appendChild(el('td', null, r.model + ' · ' + r.plate));
        var th = el('td');
        th.appendChild(badge(r.healthStatus));
        th.appendChild(el('div', 'hint', r.shared ? (r.hr + ' bpm · SpO2 ' + r.spo2 + ' %') : 'Valeurs non partagées'));
        if (r.healthReason) th.appendChild(el('div', 'hint', r.healthReason));
        tr.appendChild(th);
        var tm = el('td');
        tm.appendChild(badge(r.motoStatus));
        tm.appendChild(el('div', 'hint', r.issues ? (r.issues + ' élément(s) : ' + r.worstPart) : 'Tout est normal'));
        tr.appendChild(tm);
        tr.appendChild(el('td', null, ago(r.lastSeenSec)));
        var act = el('td');
        var a = el('a', 'btn small', 'Détails');
        a.href = '/chef/rider/' + r.id;
        act.appendChild(a);
        tr.appendChild(act);
        tb.appendChild(tr);
      });
      // carte
      var map = $('map');
      map.textContent = '';
      var lats = d.riders.map(function (r) { return r.lat; });
      var lons = d.riders.map(function (r) { return r.lon; });
      var minLat = Math.min.apply(null, lats), maxLat = Math.max.apply(null, lats);
      var minLon = Math.min.apply(null, lons), maxLon = Math.max.apply(null, lons);
      var spanLat = Math.max(maxLat - minLat, 0.002), spanLon = Math.max(maxLon - minLon, 0.002);
      d.riders.forEach(function (r) {
        var x = 30 + ((r.lon - minLon) / spanLon) * 340;
        var y = 230 - ((r.lat - minLat) / spanLat) * 200;
        var c = document.createElementNS(SVGNS, 'circle');
        c.setAttribute('cx', x.toFixed(1)); c.setAttribute('cy', y.toFixed(1)); c.setAttribute('r', '9');
        c.setAttribute('class', 'dot ' + r.status);
        var t = document.createElementNS(SVGNS, 'text');
        t.setAttribute('x', (x + 12).toFixed(1)); t.setAttribute('y', (y + 4).toFixed(1));
        t.textContent = r.name.split(' ')[0];
        map.appendChild(c);
        map.appendChild(t);
      });
      renderAlertList(d.alerts, true);
    });
  }

  function refresh() {
    return (page === 'fleet' ? loadFleet() : loadRider()).catch(function () { /* on réessaie au prochain cycle */ });
  }

  document.addEventListener('click', function (e) {
    var t = e.target;
    if (t && t.dataset && t.dataset.demo) {
      post('/api/demo', { action: t.dataset.demo, riderId: riderId }).then(refresh);
    }
    if (t && t.id === 'printQr') window.print();
  });

  if (page === 'rider' || page === 'chefRider' || page === 'fleet') {
    refresh();
    setInterval(refresh, page === 'fleet' ? 2000 : 1000);
  }
})();
