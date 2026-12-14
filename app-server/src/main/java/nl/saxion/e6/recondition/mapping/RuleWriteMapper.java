package nl.saxion.e6.recondition.mapping;

import nl.saxion.e6.recondition.api.v1.model.CreateRuleRequest;
import nl.saxion.e6.recondition.api.v1.model.RuleWriteResponse;
import nl.saxion.e6.recondition.api.v1.model.UpdateRuleRequest;
import nl.saxion.e6.recondition.service.dto.RuleWriteRequest;
import nl.saxion.e6.recondition.service.dto.RuleWriteResult;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface RuleWriteMapper {
    @Mapping(target = "recordVersion", ignore = true)
    @Mapping(target = "resetRiskCharacteristic", ignore = true)
    RuleWriteRequest map(CreateRuleRequest source);

    @Mapping(target = "ruleKey", ignore = true)
    RuleWriteRequest map(UpdateRuleRequest source);

    RuleWriteResponse map(RuleWriteResult source);
}