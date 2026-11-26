package com.esphere.validation.security;
import com.esphere.validation.controller.ValidationController;
import com.esphere.validation.service.*;
import com.esphere.validation.repository.*;
import com.esphere.validation.dto.request.*;
import com.esphere.validation.exception.ValidationException;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ValidationAccessBoundaryTest {
  ValidationService service; PrestationAccess access; ValidationController controller;
  @BeforeEach void setup(){service=mock(ValidationService.class);access=mock(PrestationAccess.class);
    controller=new ValidationController(service,access,mock(ConsommationService.class),mock(MedicamentService.class),
      mock(TypePrestationService.class),mock(ExamenService.class),mock(ConsultationRepository.class),mock(LignePrestationRepository.class));}
  @Test void deniedConsultationCannotBeReadOrCashed(){doThrow(new ValidationException("ACCESS_DENIED",403)).when(access).consultation(1);
    assertThrows(ValidationException.class,()->controller.getConsultationById(1));
    assertThrows(ValidationException.class,()->controller.encaisserConsultation(1));verifyNoInteractions(service);}
  @Test void deniedPrestationCannotBeReadOrPrinted(){doThrow(new ValidationException("ACCESS_DENIED",403)).when(access).prestation(1);
    assertThrows(ValidationException.class,()->controller.getLignesByPrestation(1));
    assertThrows(ValidationException.class,()->controller.getPrestationBon(1));verifyNoInteractions(service);}
  @Test void deniedLineCannotBeCashed(){doThrow(new ValidationException("ACCESS_DENIED",403)).when(access).ligne(1);
    assertThrows(ValidationException.class,()->controller.encaisserLigne(1));verifyNoInteractions(service);}
  @Test void providerCannotMakeStaffDecisions(){doThrow(new ValidationException("ACCESS_DENIED",403)).when(access).requireStaff();
    assertThrows(ValidationException.class,()->controller.validerConsultation(1,new ValidationConsultationRequest()));
    assertThrows(ValidationException.class,()->controller.validerLigne(1,new ValidationLigneRequest()));verifyNoInteractions(service);}
  @Test void consultationListUsesResolvedScope(){when(access.scope(null)).thenReturn("A");controller.getConsultationsPaginees(0,10,null,null,null,null,null,null,null,null);
    verify(service).getConsultationsPaginees(0,10,"A",null,null,null,null,null,null,null);}
  @Test void prestationListUsesResolvedScope(){when(access.scope(null)).thenReturn("A");controller.getPrestationsPaginees(0,10,"ordonnance",null,null,null,null,null,null,null);
    verify(service).getPrestationsPaginees(0,10,"ordonnance","A",null,null,null,null,null,null);}
}
