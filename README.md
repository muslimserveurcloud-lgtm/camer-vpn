# CAMER VPN (Android)

Application VPN Android native (Kotlin + Jetpack Compose) par Muslim Tech Dev.
Reliée au panel NEXA (tokens, essais TEST-NVPN, serveurs gratuits/Premium).

- Design néon bleu : écran de démarrage, bouton CONNECTER circulaire, écran Connecté, cartes serveur avec drapeau et ping réel.
- Onglets : Accueil, Serveurs, Protection (consommation, mon accès, contact), Réglages.
- Moteurs : SSH (payload/SNI/proxy), VLESS/VMess/Trojan (Xray), UDP Custom, SlowDNS, tun2socks (hev-socks5-tunnel).

## Compilation
GitHub Actions (`.github/workflows/build-apk.yml`) compile l'APK à chaque push sur `main`
et le publie dans les Releases. La clé de signature est dans les secrets GitHub
`CAMER_KEYSTORE_B64` et `CAMER_KEYSTORE_PASSWORD`, jamais dans le dépôt.
