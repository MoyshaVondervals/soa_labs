package lab.hr.soap;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.xml.ws.Holder;
import java.net.URI;
import java.util.List;
import lab.hr.api.model.MoveResultDto;
import lab.hr.dto.Violation;
import lab.hr.exception.ApiException;
import lab.hr.service.HrBusiness;
import lab.hr.soap.v1.HrFault;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HrSoapEndpointTest {
  @ParameterizedTest
  @ValueSource(ints = {400, 409, 410, 422, 502, 503, 504})
  void movePreservesEjbFault(int status) {
    var violations = status == 422 ? List.of(new Violation("id-from", "invalid")) : List.<Violation>of();
    var endpoint = new HrSoapEndpoint(new HrBusiness() {
      public URI fireLocation(String id) { throw new AssertionError(); }

      public MoveResultDto move(String workerId, String source, String target) {
        assertEquals(List.of("0001", "abc", "20"), List.of(workerId, source, target));
        throw new ApiException(status, "original message", violations);
      }
    });
    var fault = assertThrows(HrFault.class, () -> endpoint.moveWorker(
        "0001", "abc", "20", new Holder<>(), new Holder<>(), new Holder<>()));
    var detail = fault.getFaultInfo();
    assertEquals(status, detail.getStatus());
    assertEquals("original message", detail.getMessage());
    assertEquals(violations, detail.getViolations().stream()
        .map(value -> new Violation(value.getField(), value.getMessage())).toList());
  }
}
