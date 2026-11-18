package lab.hr.service;

import jakarta.ejb.Remote;
import java.net.URI;
import lab.hr.api.model.MoveResultDto;

@Remote
public interface HrBusiness {
  URI fireLocation(String id);

  MoveResultDto move(String workerId, String idFrom, String idTo);
}
