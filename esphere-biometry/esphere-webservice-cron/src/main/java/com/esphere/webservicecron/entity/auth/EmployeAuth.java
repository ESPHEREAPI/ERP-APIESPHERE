package com.esphere.webservicecron.entity.auth;

import jakarta.persistence.*;
import lombok.Getter;

@Entity
@Table(name = "dbx45ty_employe")
@Getter
public class EmployeAuth {

    @Id
    @Column(name = "id")
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "utilisateur_id")
    private UtilisateurAuth utilisateur;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "profil_id")
    private ProfilAuth profil;
}
