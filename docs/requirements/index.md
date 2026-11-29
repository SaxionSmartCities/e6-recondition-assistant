# Documentation Index

Welcome to the RepairAssistent documentation. This guide provides an overview of the system designed to support non-technical staff in reconditioning household electrical and electronic devices.

## 1. Core Concepts & Requirements
- **[High Level Requirements](High_level_requirements.md)**: Describes the "Replace skill with system" principle and the five-layer support model for non-technical staff.
- **[Functional Requirements](Functional_Requirements.md)**: Detailed functional specifications for the guided application, covering job lifecycle, device classification, and safety gates.
- **[User Stories](User_Stories.md)**: Agile user stories mapped to epics, translating functional requirements into deliverable features for operators and supervisors.
- **[Layered Configuration Model](layered-configuration-visual.md)**: Visual explanation of how global and organization-specific configurations are resolved.

## 2. Process & Compliance
- **[Device Eligibility Decision Tree](Device_Eligibility_Decision_Tree_Non_Technical_Handling.md)**: System-enforced logic to determine if a device is safe and simple enough for non-technical reconditioning.
- **[Regulatory Compliance Mapping](Regulatory_Compliance_Mapping_Guided_Reconditioning.md)**: Maps EU regulations (WEEE, CE, GDPR) to system mechanisms to ensure compliance by design.

## 3. Technical Implementation
- **[Persistence Layer Advice](../analysis/Persistence_Layer_Advice.md)**: Technical recommendations for using PostgreSQL (JSONB) and object storage to handle configuration and media assets.
- **[Concrete Data Model](../design/Concrete_Data_model.md)**: Specifies the data structures for versioned device configurations, organization overrides, and runtime resolution.

## 4. Configuration & Appendices
- **[Functional Requirements Appendix](Functional_Requirements_Appendix.md)**: A template for defining device-specific configurations without altering core application logic.
- **[Appendix Vacuum Cleaner Configuration Example](Appendix_Vacuum_Cleaner_Configuration_Example.md)**: A fully-realized example of a device configuration for vacuum cleaners, serving as a reference for other device types.

---
[Return to main documentation index](../index.md)
