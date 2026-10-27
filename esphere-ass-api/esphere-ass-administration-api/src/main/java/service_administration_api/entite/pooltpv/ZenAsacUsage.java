/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package service_administration_api.entite.pooltpv;



import jakarta.persistence.*;
import java.io.Serializable;

@Entity
@Table(name = "ZEN_ASAC_USAGE")
public class ZenAsacUsage implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "CODEUSA", length = 10, nullable = false)
    private String codeUsa;

    @Column(name = "LIBEUSA", length = 100)
    private String libeUsa;

    public ZenAsacUsage() {
    }

    public ZenAsacUsage(String codeUsa, String libeUsa) {
        this.codeUsa = codeUsa;
        this.libeUsa = libeUsa;
    }

    public String getCodeUsa() {
        return codeUsa;
    }

    public void setCodeUsa(String codeUsa) {
        this.codeUsa = codeUsa;
    }

    public String getLibeUsa() {
        return libeUsa;
    }

    public void setLibeUsa(String libeUsa) {
        this.libeUsa = libeUsa;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ZenAsacUsage)) return false;
        ZenAsacUsage that = (ZenAsacUsage) o;
        return codeUsa != null && codeUsa.equals(that.codeUsa);
    }

    @Override
    public int hashCode() {
        return 31;
    }
}

