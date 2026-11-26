package com.esphere.webservicecron.entity.auth;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "dbx45ty_utilisateur")
@Getter
@Setter
public class UtilisateurAuth {

    @Id
    @Column(name = "id")
    private Integer id;

    @Column(name = "login")
    private String login;

    @Column(name = "mot_passe")
    private String motPasse;

    @Column(name = "nom")
    private String nom;

    @Column(name = "prenom")
    private String prenom;

    @Column(name = "statut")
    private String statut;

    @Column(name = "supprime")
    private String supprime;

    @OneToOne(mappedBy = "utilisateur", fetch = FetchType.EAGER)
    private EmployeAuth employe;
}
