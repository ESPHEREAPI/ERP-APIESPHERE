package service_administration_api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import service_administration_api.entite.ZenUser;

import java.util.Date;
import java.util.Optional;

@Repository
public interface ZenUserRepository extends JpaRepository<ZenUser, Long> {

    Optional<ZenUser> findByUsername(String username);

    /** Persiste le hash BCrypt et marque l'utilisateur comme migré en un seul UPDATE */
    @Modifying
    @Transactional
    @Query("""
        UPDATE ZenUser u
        SET    u.passwordHash      = :hash,
               u.isOracleMigrated  = 1,
               u.firstLoginAt      = CASE WHEN u.firstLoginAt IS NULL THEN :now ELSE u.firstLoginAt END,
               u.lastLoginAt       = :now,
               u.updatedAt         = :now
        WHERE  u.username = :username
    """)
    int migrateUser(@Param("username") String username,
                    @Param("hash")     String hash,
                    @Param("now")      Date   now);

    /** Met à jour uniquement la date de dernière connexion */
    @Modifying
    @Transactional
    @Query("""
        UPDATE ZenUser u
        SET    u.lastLoginAt = :now,
               u.updatedAt   = :now
        WHERE  u.username = :username
    """)
    int updateLastLogin(@Param("username") String username,
                        @Param("now")      Date   now);
}
