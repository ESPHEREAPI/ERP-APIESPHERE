package service_administration_api.DTO;

import java.util.ArrayList;
import java.util.List;

public class MenuTreeItemDTO {

    private String codeModu;
    private String menuAsso;   // MENUASSO — code du menu parent (null = top-level)
    private String label;      // DESIMODU
    private String formAppl;   // FORMAPPL
    private Integer ordre;     // ORDRAFFI
    private List<MenuTreeItemDTO> children = new ArrayList<>();

    public MenuTreeItemDTO() {}

    public MenuTreeItemDTO(String codeModu, String menuAsso, String label, String formAppl, Integer ordre) {
        this.codeModu  = codeModu;
        this.menuAsso  = menuAsso;
        this.label     = label;
        this.formAppl  = formAppl;
        this.ordre     = ordre;
    }

    public String getCodeModu()               { return codeModu;  }
    public String getMenuAsso()               { return menuAsso;  }
    public String getLabel()                  { return label;     }
    public String getFormAppl()               { return formAppl;  }
    public Integer getOrdre()                 { return ordre;     }
    public List<MenuTreeItemDTO> getChildren(){ return children;  }

    public void setCodeModu(String codeModu)               { this.codeModu = codeModu; }
    public void setMenuAsso(String menuAsso)               { this.menuAsso = menuAsso; }
    public void setLabel(String label)                     { this.label    = label;    }
    public void setFormAppl(String formAppl)               { this.formAppl = formAppl; }
    public void setOrdre(Integer ordre)                    { this.ordre    = ordre;    }
    public void setChildren(List<MenuTreeItemDTO> children){ this.children  = children; }
    public void addChild(MenuTreeItemDTO child)            { this.children.add(child); }
}
