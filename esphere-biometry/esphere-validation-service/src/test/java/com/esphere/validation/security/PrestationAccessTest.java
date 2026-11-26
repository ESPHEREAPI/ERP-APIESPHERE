package com.esphere.validation.security;
import com.esphere.validation.entity.*;
import com.esphere.validation.repository.*;
import com.esphere.validation.exception.ValidationException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockHttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PrestationAccessTest {
    private static final String KEY="test-only-key-not-for-production-12345678901234567890";
    MockHttpServletRequest req;
    ConsultationRepository cs; PrestationRepository ps; LignePrestationRepository ls; VisiteRepository vs;
    PrestationAccess access;
    @BeforeEach void setup(){req=new MockHttpServletRequest();cs=mock(ConsultationRepository.class);
      ps=mock(PrestationRepository.class);ls=mock(LignePrestationRepository.class);vs=mock(VisiteRepository.class);
      access=new PrestationAccess(req,KEY,cs,ps,ls,vs);}
    void login(String role,String own){
      req.addHeader("Authorization","Bearer "+token(role,own,KEY,600000));
    }
    String token(String role,String own,String key,long ttl){return Jwts.builder().subject("test-user")
      .claim("profilCode",role).claim("prestId",own).expiration(new Date(System.currentTimeMillis()+ttl))
      .signWith(Keys.hmacShaKeyFor(key.getBytes(StandardCharsets.UTF_8))).compact();}
    void denied(Runnable r,int status){assertEquals(status,assertThrows(ValidationException.class,r::run).getStatus());}
    @Test void noIdentityHeadersCanReplaceJwt(){req.addHeader("X-Profil-Code","SUP_ADMIN");denied(()->access.scope(null),401);}
    @Test void missingProviderFailsClosed(){login("PHARMACIE","");denied(()->access.scope(null),403);}
    @Test void providerCannotSearchAnotherOrRemoveScope(){login("PHARMACIE","A");assertEquals("A",access.scope(null));assertEquals("A",access.scope(""));assertEquals("A",access.scope("A"));denied(()->access.scope("B"),403);}
    @Test void staffSearchesRemainAvailable(){for(String role:List.of("SERVICE_SANTE","SUP_ADMIN")){req.removeHeader("Authorization");login(role,"");assertNull(access.scope(null));assertEquals("B",access.scope("B"));access.requireStaff();}}
    @Test void providerCannotValidateOrReject(){login("PHARMACIE","A");denied(access::requireStaff,403);}
    @Test void foreignPrestationAndLineAreDenied(){login("PHARMACIE","A");when(ps.findById(9)).thenReturn(Optional.of(Prestation.builder().id(9).prestataireId("B").build()));when(ls.findById(10)).thenReturn(Optional.of(LignePrestation.builder().id(10).prestationId(9).prestataireId("A").build()));denied(()->access.prestation(9),403);denied(()->access.ligne(10),403);}
    @Test void ownPrestationDoesNotUseOriginalVisitOwner(){login("PHARMACIE","A");when(ps.findById(9)).thenReturn(Optional.of(Prestation.builder().id(9).visiteId("VISIT-B").prestataireId("A").build()));access.prestation(9);verifyNoInteractions(vs);}
    @Test void consultationUsesVisitOwner(){login("PRESTATAIRE","A");when(cs.findById(1)).thenReturn(Optional.of(Consultation.builder().id(1).visiteId("V").build()));when(vs.findById("V")).thenReturn(Optional.of(Visite.builder().id("V").prestataireId("B").build()));denied(()->access.consultation(1),403);}
    @Test void expiredAndForgedTokensFail(){req.addHeader("Authorization","Bearer "+token("SUP_ADMIN","",KEY,-1000));denied(access::requireStaff,401);req.removeHeader("Authorization");req.addHeader("Authorization","Bearer "+token("SUP_ADMIN","",KEY+"wrong",600000));denied(access::requireStaff,401);}
    @Test void missingSecretFailsClosed(){login("SUP_ADMIN","");var unconfigured=new PrestationAccess(req,"",cs,ps,ls,vs);denied(unconfigured::requireStaff,503);}
}
