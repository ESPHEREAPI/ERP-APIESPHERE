/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package service_administration_api.entite.pooltpv;



import jakarta.persistence.*;
import java.io.Serializable;

@Entity
@Table(name = "ZEN_ASAC_GENRE")
public class ZenAsacGenre implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "CODGENRE", length = 10, nullable = false)
    private String codGenre;

    @Column(name = "LIBGENRE", length = 100)
    private String libGenre;

    public ZenAsacGenre() {
    }

    public ZenAsacGenre(String codGenre, String libGenre) {
        this.codGenre = codGenre;
        this.libGenre = libGenre;
    }

    public String getCodGenre() {
        return codGenre;
    }

    public void setCodGenre(String codGenre) {
        this.codGenre = codGenre;
    }

    public String getLibGenre() {
        return libGenre;
    }

    public void setLibGenre(String libGenre) {
        this.libGenre = libGenre;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ZenAsacGenre)) return false;
        ZenAsacGenre that = (ZenAsacGenre) o;
        return codGenre != null && codGenre.equals(that.codGenre);
    }

    @Override
    public int hashCode() {
        return 31;
    }
}
