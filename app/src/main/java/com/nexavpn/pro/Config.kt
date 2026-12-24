package com.nexavpn.pro

/**
 * Base Supabase CAMER VPN PRO. Seule la clé publique (publishable) est ici :
 * aucun identifiant de serveur n'est codé dans l'APK, ils arrivent par validate_code.
 * Ne JAMAIS mettre de clé service_role dans l'application.
 */
object Config {
    const val SUPABASE_URL = "https://pefvecfkjxkkbkpvubkp.supabase.co"
    const val SUPABASE_KEY = "sb_publishable_DCUUMeKBrhQ9uR0_6IW4HQ_xmy-kbWy"
    const val PORTAL_URL = "https://panel-camervpn.surge.sh"
    const val TUTORIAL_URL = "https://panel-camervpn.surge.sh"

    /** Sans réseau avant une connexion, on accepte la dernière validation réussie si elle date de moins de 12 h. */
    const val OFFLINE_GRACE_MS = 12L * 3600_000L
}
