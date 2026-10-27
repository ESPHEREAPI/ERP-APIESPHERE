package service_administration_api.DTO;

public class SubMenuItemDTO {

    private String codeModu;
    private String label;     // DESIMODU
    private String formAppl;  // FORMAPPL — nom du formulaire Oracle (futur mapping routes)
    private Integer ordre;    // ORDRAFFI

    public SubMenuItemDTO() {}

    public SubMenuItemDTO(String codeModu, String label, String formAppl, Integer ordre) {
        this.codeModu  = codeModu;
        this.label     = label;
        this.formAppl  = formAppl;
        this.ordre     = ordre;
    }

    public String getCodeModu()  { return codeModu;  }
    public String getLabel()     { return label;     }
    public String getFormAppl()  { return formAppl;  }
    public Integer getOrdre()    { return ordre;     }

    public void setCodeModu(String codeModu)   { this.codeModu  = codeModu;  }
    public void setLabel(String label)         { this.label     = label;     }
    public void setFormAppl(String formAppl)   { this.formAppl  = formAppl;  }
    public void setOrdre(Integer ordre)        { this.ordre     = ordre;     }
}
