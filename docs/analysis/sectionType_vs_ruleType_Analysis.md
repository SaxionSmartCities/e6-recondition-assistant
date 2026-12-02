# Domain Formalization: ConfigSectionDefinition

Following the analysis of the domain model and architectural requirements, we have formalized the relationship between sections and rules by introducing `ConfigSectionDefinition`.

---

## 1. Definition and Scope

| Attribute | Entity | Data Type | Meaning |
| :--- | :--- | :--- | :--- |
| **`ruleType`** | `Rule` | `RuleType` (Enum) | Defines the **intrinsic identity** of a business rule. |
| **`ruleType`** | `ConfigSectionDefinition` | `RuleType` (Enum) | Defines the **allowed content type** for sections of this definition. |
| **`definition`** | `ConfigurationSection` | `ConfigSectionDefinition` | Links a section to its formal definition (name and rule type). |

---

## 2. Formalized Relationship

`ConfigSectionDefinition` acts as the formal bridge between the container (`ConfigurationSection`) and the content (`Rule`).

*   **Complementary Roles**: `ConfigSectionDefinition` defines the "template", while `ConfigurationSection` is the "instance" within a configuration version.
*   **The Filtering Anchor**: In the GUI, `ConfigurationSection.definition.ruleType` acts as the filter criteria. If a section's definition specifies `SAFETY_GATE`, the application only allows rules of type `SAFETY_GATE`.
*   **Explicit Mapping**: The relationship is now **explicitly enforced** at the domain level.

---

## 3. Benefits of Formalization

*   **Type Safety**: The Java compiler and JPA ensure that sections are linked to valid definitions.
*   **Centralized Configuration**: Section names and their corresponding rule types are managed in a single table (`config_section_definition`), avoiding magic strings in `ConfigurationSection`.
*   **Simplified Overrides**: `ConfigurationMediaAsset` now links directly to `ConfigSectionDefinition` instead of using a loose `section_key` string.

---

## 5. Candidate Configuration Section Names

Based on the **High-Level Requirements** and **Functional Requirements**, the following are candidate names for 
`ConfigurationSection` (to be used as `sectionKey` or `sectionType`). These align with the mandatory modules and 
logical steps of the reconditioning workflow. These are examples, not mandatory section names.

### Core Workflow Sections (Sequence-based)
*   **`initial-evidence`**: For the mandatory "as received" photo.
*   **`identification`**: For device category selection and UNU-key assignment.
*   **`risk-profiling`**: For defining risk attributes like battery or heating elements.
*   **`safety-gate`**: The non-negotiable first safety check.
*   **`visual-inspection`**: External checklist for housing, controls, and ports.
*   **`functional-test`**: Basic scripted tests to see if the device powers on.
*   **`performance-validation`**: Qualitative testing (heat, sound, movement).
*   **`corrective-actions`**: Approved resolutions like cleaning or component reseating.
*   **`reassembly`**: Finishing checklist and reinstallation confirmation.
*   **`final-quality-gate`**: Repeated functional tests and outcome classification.

---

## 6. Recommended Formalization

To enable reliable filtering in the GUI and validation in the API, the relationship should be formalized:

*   **Introduce a Mapping Registry**: Create a service or utility (e.g., `SectionRuleCompatibility`) that defines which `RuleType`s are valid for which `sectionType`.
*   **Enum for `sectionType`**: Convert `sectionType` to an Enum. This allows the Java compiler to ensure consistency and makes it easy to attach metadata (like `allowedRuleTypes`) to each section type.
*   **API Enforcement**:
    *   **GET `/api/rules?sectionType=...`**: The backend should look up the allowed `RuleType`s for that section and filter the results.
    *   **POST/PUT `ConfigSectionRule`**: The service layer must validate that the rule being added is compatible with the section's type.
