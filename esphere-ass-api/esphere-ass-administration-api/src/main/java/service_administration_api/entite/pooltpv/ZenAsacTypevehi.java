/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package service_administration_api.entite.pooltpv;



import jakarta.persistence.*;
import java.io.Serializable;

@Entity
@Table(name = "ZEN_ASAC_TYPEVEHI")
public class ZenAsacTypevehi implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "CODETYPE", length = 10, nullable = false)
    private String codeType;

    @Column(name = "LIBETYPE", length = 100)
    private String libeType;

    public ZenAsacTypevehi() {
    }

    public ZenAsacTypevehi(String codeType, String libeType) {
        this.codeType = codeType;
        this.libeType = libeType;
    }

    public String getCodeType() {
        return codeType;
    }

    public void setCodeType(String codeType) {
        this.codeType = codeType;
    }

    public String getLibeType() {
        return libeType;
    }

    public void setLibeType(String libeType) {
        this.libeType = libeType;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ZenAsacTypevehi)) return false;
        ZenAsacTypevehi that = (ZenAsacTypevehi) o;
        return codeType != null && codeType.equals(that.codeType);
    }

    @Override
    public int hashCode() {
        return 31;
    }
}
