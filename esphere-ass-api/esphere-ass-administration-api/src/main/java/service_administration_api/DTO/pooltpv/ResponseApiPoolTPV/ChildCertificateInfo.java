/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package service_administration_api.DTO.pooltpv.ResponseApiPoolTPV;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ChildCertificateInfo(
        @JsonProperty("reference")
        String reference,
        @JsonProperty("certificate_type")
        CodeName certificateType,
        @JsonProperty("state")
        CertificateState state,
        @JsonProperty("download_link")
        String downloadLink,
        @JsonProperty("starts_at")
        String startsAt,
        @JsonProperty("ends_at")
        String endsAt) {

}
