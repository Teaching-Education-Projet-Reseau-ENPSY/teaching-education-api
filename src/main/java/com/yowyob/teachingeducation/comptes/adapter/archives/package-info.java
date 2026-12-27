/**
 * Rangement provisoire des archives d'export (CU02), en attendant que la façade fichiers de M9
 * range un fichier produit par le serveur : l'archive est gardée en base (comptes_export_archive)
 * et délivrée par un lien signé HMAC de 15 minutes au plus, sous /api/public/. Ce paquet entier
 * disparaîtra au branchement de M9 ; le service et le contrat ne changent pas.
 */
package com.yowyob.teachingeducation.comptes.adapter.archives;
