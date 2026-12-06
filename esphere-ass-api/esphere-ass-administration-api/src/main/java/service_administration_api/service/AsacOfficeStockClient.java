package service_administration_api.service;

import com.fasterxml.jackson.databind.*;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.*;
import org.springframework.web.util.UriComponentsBuilder;
import service_administration_api.DTO.stock.OfficeStockSnapshot;

@Service
public class AsacOfficeStockClient {
    private final CertificateService certificates;
    private final RestTemplate http;
    private final ObjectMapper mapper;
    @Value("${api.external.url.office-stock}") private String url;
    @Value("${api.compagny.name}") private String organization;
    public AsacOfficeStockClient(@Lazy CertificateService certificates, RestTemplate http, ObjectMapper mapper) {
        this.certificates=certificates;this.http=http;this.mapper=mapper;
    }
    public OfficeStockSnapshot fetch(String office,String username) {
        for(int attempt=0;attempt<2;attempt++) {
            try {
                String token=certificates.JwtLoginCertificate(username);
                var headers=new HttpHeaders(); headers.setBearerAuth(token);headers.setAccept(List.of(MediaType.APPLICATION_JSON));
                var uri=UriComponentsBuilder.fromUriString(url).buildAndExpand(Map.of("organization",organization,"office",office)).encode().toUri();
                var response=http.exchange(uri,HttpMethod.GET,new HttpEntity<>(headers),String.class);
                if(response.getStatusCode().value()!=200) throw new IllegalStateException("STOCK_CHECK.INVALID_RESPONSE");
                return parse(response.getBody(),office,organization);
            } catch(HttpClientErrorException e) {
                if(e.getStatusCode().value()==401 && attempt==0) continue;
                throw new IllegalStateException(e.getStatusCode().value()==403 ? "STOCK_CHECK.FORBIDDEN" : "STOCK_CHECK.UNAVAILABLE");
            } catch(IllegalStateException e) { throw e; }
            catch(Exception e) { throw new IllegalStateException("STOCK_CHECK.UNAVAILABLE"); }
        }
        throw new IllegalStateException("STOCK_CHECK.UNAVAILABLE");
    }
    OfficeStockSnapshot parse(String body,String office,String org) {
        try {
            JsonNode data=mapper.readTree(body).path("data");
            if(!office.equals(data.path("office").path("code").asText())
                || !org.equals(data.path("office").path("organization").path("code").asText()))
                throw new IllegalStateException("STOCK_CHECK.WRONG_OFFICE");
            int delivered=count(data,"delivered"),used=count(data,"used"),remaining=count(data,"remaining");
            if((long)used+remaining!=delivered) throw new IllegalStateException("STOCK_CHECK.INVALID_RESPONSE");
            return new OfficeStockSnapshot(office,data.path("office").path("name").asText(office),org,delivered,used,remaining,OffsetDateTime.now());
        } catch(IllegalStateException e) {throw e;}
        catch(Exception e) {throw new IllegalStateException("STOCK_CHECK.INVALID_RESPONSE");}
    }
    private int count(JsonNode node,String key) {
        JsonNode value=node.path(key);
        if(!value.isIntegralNumber() || !value.canConvertToInt() || value.intValue()<0)
            throw new IllegalStateException("STOCK_CHECK.INVALID_RESPONSE");
        return value.intValue();
    }
}
