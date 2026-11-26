package com.esphere.webservicecron.entity.auth;

import jakarta.persistence.*;
import lombok.Getter;

@Entity
@Table(name = "dbx45ty_profil")
@Getter
public class ProfilAuth {

    @Id
    @Column(name = "id")
    private Integer id;

    @Column(name = "code")
    private String code;

    @Column(name = "type_profil")
    private String typeProfil;
}
