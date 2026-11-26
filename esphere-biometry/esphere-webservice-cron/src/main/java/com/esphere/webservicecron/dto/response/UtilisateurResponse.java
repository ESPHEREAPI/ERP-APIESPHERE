package com.esphere.webservicecron.dto.response;

import com.esphere.webservicecron.entity.auth.UtilisateurAuth;
import lombok.Getter;

@Getter
public class UtilisateurResponse {
    private final Integer id;
    private final String login;
    private final String nom;
    private final String prenom;
    private final String statut;
    private final String profilCode;
    private final String profilLibelle;

    public UtilisateurResponse(UtilisateurAuth u) {
        this.id      = u.getId();
        this.login   = u.getLogin();
        this.nom     = u.getNom();
        this.prenom  = u.getPrenom();
        this.statut  = u.getStatut();
        boolean hasEmploye = u.getEmploye() != null && u.getEmploye().getProfil() != null;
        this.profilCode    = hasEmploye ? u.getEmploye().getProfil().getCode() : null;
        this.profilLibelle = hasEmploye ? u.getEmploye().getProfil().getTypeProfil() : null;
    }
}
