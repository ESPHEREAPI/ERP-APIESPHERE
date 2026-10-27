package service_administration_api.entite;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.io.Serializable;
import java.util.Date;

/**
 * Utilisateurs applicatifs — migration progressive depuis POSTE_TRAVAIL.
 *
 * PASSWORD_HASH null      → première connexion, passe par Oracle
 * IS_ORACLE_MIGRATED = 1  → BCrypt stocké, Oracle n'est plus sollicité
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "ZEN_USERS")
public class ZenUser implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "seq_zen_users")
    @SequenceGenerator(name = "seq_zen_users", sequenceName = "SEQ_ZEN_USERS", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    @Column(name = "USERNAME", nullable = false, unique = true, length = 30)
    private String username;

    /** Hash BCrypt du mot de passe — null jusqu'à la première connexion Oracle réussie */
    @Column(name = "PASSWORD_HASH", length = 255)
    private String passwordHash;

    @Column(name = "NOM_COMPLET", length = 100)
    private String nomComplet;

    @Column(name = "EMAIL", length = 100)
    private String email;

    @Column(name = "GSM", length = 20)
    private String gsm;

    @Column(name = "CODE_AGENCE")
    private Integer codeAgence;

    @Column(name = "CODE_PROFIL")
    private Integer codeProfil;

    @Column(name = "LANGUE", length = 3)
    @Builder.Default
    private String langue = "FR";

    /** 1 = compte actif, 0 = désactivé */
    @Column(name = "IS_ACTIVE", nullable = false)
    @Builder.Default
    private Integer isActive = 1;

    /**
     * 0 = pas encore migré (Oracle requis à la prochaine connexion)
     * 1 = migré (BCrypt en base, Oracle non sollicité)
     */
    @Column(name = "IS_ORACLE_MIGRATED", nullable = false)
    @Builder.Default
    private Integer isOracleMigrated = 0;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "FIRST_LOGIN_AT")
    private Date firstLoginAt;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "LAST_LOGIN_AT")
    private Date lastLoginAt;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "CREATED_AT", nullable = false, updatable = false)
    @Builder.Default
    private Date createdAt = new Date();

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "UPDATED_AT", nullable = false)
    @Builder.Default
    private Date updatedAt = new Date();

    @PreUpdate
    private void onUpdate() {
        this.updatedAt = new Date();
    }

    public boolean isActive()          { return Integer.valueOf(1).equals(this.isActive); }
    public boolean isOracleMigrated()  { return Integer.valueOf(1).equals(this.isOracleMigrated); }
    public boolean hasPasswordHash()   { return this.passwordHash != null && !this.passwordHash.isBlank(); }
}
