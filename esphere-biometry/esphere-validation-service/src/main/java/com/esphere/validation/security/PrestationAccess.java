package com.esphere.validation.security;

import com.esphere.validation.exception.ValidationException;
import com.esphere.validation.repository.*;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Object-level authorization. Never trusts caller-supplied identity headers. */
@Component
public class PrestationAccess {
    private final HttpServletRequest request;
    private final String secret;
    private final ConsultationRepository consultations;
    private final PrestationRepository prestations;
    private final LignePrestationRepository lignes;
    private final VisiteRepository visites;
    public PrestationAccess(HttpServletRequest request,
            @Value("${esphere.jwt.secret:}") String secret,
            ConsultationRepository consultations, PrestationRepository prestations,
            LignePrestationRepository lignes, VisiteRepository visites) {
        this.request=request; this.secret=secret; this.consultations=consultations;
        this.prestations=prestations; this.lignes=lignes; this.visites=visites;
    }
    private Claims identity() {
        String bearer=request.getHeader("Authorization");
        if (secret.isBlank()) throw new ValidationException("AUTH_CONFIGURATION_REQUIRED",503);
        if (bearer==null || !bearer.startsWith("Bearer ")) throw new ValidationException("AUTH_REQUIRED",401);
        try {
            Claims c=Jwts.parser().verifyWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)))
                .build().parseSignedClaims(bearer.substring(7)).getPayload();
            if(c.getExpiration()==null || c.getSubject()==null || c.get("profilCode",String.class)==null)
                throw new IllegalArgumentException();
            return c;
        } catch(Exception e) { throw new ValidationException("AUTH_REQUIRED",401); }
    }
    private boolean staff(Claims c) {
        return Set.of("SERVICE_SANTE","SUP_ADMIN").contains(c.get("profilCode",String.class));
    }
    public void requireStaff() {
        if(!staff(identity())) throw new ValidationException("ACCESS_DENIED",403);
    }
    public String scope(String requested) {
        Claims c=identity();
        if(staff(c)) return requested;
        String own=c.get("prestId",String.class);
        if(own==null || own.isBlank()) throw new ValidationException("ACCESS_DENIED",403);
        if(requested!=null && !requested.isBlank() && !own.equals(requested))
            throw new ValidationException("ACCESS_DENIED",403);
        return own;
    }
    public void owner(String owner) {
        Claims c=identity();
        if(staff(c)) return;
        String own=c.get("prestId",String.class);
        if(own==null || own.isBlank() || !own.equals(owner)) throw new ValidationException("ACCESS_DENIED",403);
    }
    public void consultationVisit(String code) {
        identity();
        var v=visites.findByCodeCourt(code).or(() -> visites.findById(code))
            .orElseThrow(()->new ValidationException("NOT_FOUND",404));
        owner(v.getPrestataireId());
    }
    public void consultation(Integer id) {
        identity();
        var c=consultations.findById(id).orElseThrow(()->new ValidationException("NOT_FOUND",404));
        owner(visites.findById(c.getVisiteId()).orElseThrow(()->new ValidationException("NOT_FOUND",404)).getPrestataireId());
    }
    public void prestation(Integer id) {
        identity();
        owner(prestations.findById(id).orElseThrow(()->new ValidationException("NOT_FOUND",404)).getPrestataireId());
    }
    public void ligne(Integer id) {
        identity();
        var l=lignes.findById(id).orElseThrow(()->new ValidationException("NOT_FOUND",404));
        prestation(l.getPrestationId());
        owner(l.getPrestataireId());
    }
}
