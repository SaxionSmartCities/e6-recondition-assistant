package nl.saxion.e6.recondition.mapping;

import java.util.List;
import nl.saxion.e6.recondition.api.v1.model.RiskCharacteristic;
import nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicOverride;
import nl.saxion.e6.recondition.domain.RiskCharacteristicOverrideAction;
import nl.saxion.e6.recondition.service.RiskCharacteristicService.OverrideData;
import nl.saxion.e6.recondition.service.RiskCharacteristicService.RiskData;
import org.mapstruct.Mapper;

@Mapper
public interface RiskCharacteristicMapper {
  RiskCharacteristic map(RiskData source);

  List<RiskCharacteristic> mapRisks(List<RiskData> source);

  RiskCharacteristicOverride map(OverrideData source);

  List<RiskCharacteristicOverride> mapOverrides(List<OverrideData> source);

  RiskCharacteristicOverrideAction map(
      nl.saxion.e6.recondition.api.v1.model.RiskCharacteristicOverrideAction source);
}