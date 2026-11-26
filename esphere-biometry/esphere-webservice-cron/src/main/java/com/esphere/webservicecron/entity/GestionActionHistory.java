package com.esphere.webservicecron.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "gestion_action_history")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GestionActionHistory {

    public static final String BLOCAGE_POLICE          = "BLOCAGE_POLICE";
    public static final String DEBLOCAGE_POLICE        = "DEBLOCAGE_POLICE";
    public static final String DESACTIVATION_ADHERENT  = "DESACTIVATION_ADHERENT";
    public static final String REACTIVATION_ADHERENT   = "REACTIVATION_ADHERENT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "type_action", nullable = false, length = 40)
    private String typeAction;

    @Column(name = "operateur", nullable = false, length = 100)
    private String operateur;

    @Column(name = "police", length = 50)
    private String police;

    @Column(name = "code_adherent", length = 50)
    private String codeAdherent;

    @Column(name = "raison", length = 500)
    private String raison;

    @Column(name = "nb_adherents")
    private Integer nbAdherents;

    @Column(name = "nb_ayants_droit")
    private Integer nbAyantsDroit;

    @Column(name = "date_action", nullable = false)
    private LocalDateTime dateAction;

    @Column(name = "succes", nullable = false)
    private boolean succes;
}
