package service_administration_api.DTO;

import java.math.BigDecimal;
import java.math.BigInteger;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PosteTravailDTO {

    private String nomUtil;
    private Integer codeinte;
    private String libeInte;          // libellé intermédiaire (lecture seule)
    private String noefpotr;          // nom complet utilisateur
    private Integer codpropr;         // code profil principal
    private String libeProf;          // libellé profil (lecture seule)
    private Integer entigest;         // entité
    private String libeEnti;          // libellé entité (lecture seule)
    private Integer intgessi;         // entité sinistre
    private String libeEntiSin;       // libellé entité sinistre (lecture seule)
    private String chemword;          // chemin Word
    private String nombacat;
    private String natuutil;
    private String nomimpat;
    private String suivsini;
    private String aucrasva;
    private String ctrimpat;
    private String aczoatpr;
    private String abreuser;
    private String forinteq;
    private String ousisusi;
    private String forintre;
    private String flagfoia;
    private Integer fixerecu;
    private String valtecre;
    private String valcomre;
    private String fordevat;
    private String codelang;
    private Integer agenenca;
    private String libeAgenEnca;
    private Short caisrece;
    private Short caisdepe;
    private String flagstoc;
    private Short autocomp;
    private String autaccbe;
    private Integer sitecomp;
    private String libeSiteComp;
    private BigDecimal tauencco;
    private String devarapp;
    private Integer caischeq;
    private String recutech;
    private String mailuser;
    private BigInteger gsmUser;
    private String condwher;
    private Long codageba;
    private Integer codbanba;
    private Short nivvisdo;
}
