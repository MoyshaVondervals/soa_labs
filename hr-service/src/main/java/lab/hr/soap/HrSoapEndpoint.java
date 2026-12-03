package lab.hr.soap;

import jakarta.ejb.EJB;
import jakarta.jws.WebService;
import jakarta.xml.ws.Holder;
import lab.hr.exception.ApiException;
import lab.hr.service.HrBusiness;
import lab.hr.soap.v1.FaultDetail;
import lab.hr.soap.v1.HrFault;
import lab.hr.soap.v1.HrPortType;
import lab.hr.soap.v1.Violation;
import lab.hr.soap.v1.Worker;

@WebService(endpointInterface = "lab.hr.soap.v1.HrPortType", targetNamespace = "urn:soa:hr:v1",
    serviceName = "HrSoapService", portName = "HrPort", wsdlLocation = "WEB-INF/wsdl/hr-v1.wsdl")
public class HrSoapEndpoint implements HrPortType {
  @EJB private HrBusiness business;

  public HrSoapEndpoint() {}

  HrSoapEndpoint(HrBusiness business) {
    this.business = business;
  }

  @Override
  public String getFireLocation(String id) throws HrFault {
    try {
      return business.fireLocation(id).toString();
    } catch (ApiException e) {
      throw fault(e);
    }
  }

  @Override
  public void moveWorker(String workerId, String idFrom, String idTo,
      Holder<Worker> worker, Holder<Long> organizationFrom, Holder<Long> organizationTo) throws HrFault {
    try {
      var result = business.move(workerId, idFrom, idTo);
      worker.value = SoapWorkerMapper.worker(result.getWorker());
      organizationFrom.value = result.getOrganizationFrom();
      organizationTo.value = result.getOrganizationTo();
    } catch (ApiException e) {
      throw fault(e);
    }
  }

  private static HrFault fault(ApiException e) {
    var detail = new FaultDetail();
    detail.setStatus(e.getStatus());
    detail.setMessage(e.getMessage());
    for (var source : e.getViolations()) {
      var violation = new Violation();
      violation.setField(source.field());
      violation.setMessage(source.message());
      detail.getViolations().add(violation);
    }
    return new HrFault(e.getMessage(), detail);
  }
}
