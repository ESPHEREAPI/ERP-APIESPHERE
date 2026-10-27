/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package service_administration_api.entite.pooltpv;



import jakarta.persistence.*;
import java.io.Serializable;

@Entity
@Table(name = "ZEN_ASAC_PROF")
public class ZenAsacProf implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "CODEPROF", length = 10, nullable = false)
    private String codeProf;

    @Column(name = "LIBEPROF", length = 100)
    private String libeProf;

    public ZenAsacProf() {
    }

    public ZenAsacProf(String codeProf, String libeProf) {
        this.codeProf = codeProf;
        this.libeProf = libeProf;
    }

    public String getCodeProf() {
        return codeProf;
    }

    public void setCodeProf(String codeProf) {
        this.codeProf = codeProf;
    }

    public String getLibeProf() {
        return libeProf;
    }

    public void setLibeProf(String libeProf) {
        this.libeProf = libeProf;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ZenAsacProf)) return false;
        ZenAsacProf that = (ZenAsacProf) o;
        return codeProf != null && codeProf.equals(that.codeProf);
    }

    @Override
    public int hashCode() {
        return 31;
    }
}