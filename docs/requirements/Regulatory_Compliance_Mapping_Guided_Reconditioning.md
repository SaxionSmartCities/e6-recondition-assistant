# Regulatory & Compliance Mapping
# Guided Reconditioning Application – EU Context

> **Review status: Needs review.** See the [requirements index](index.md). This mapping is not legal advice or evidence of compliance; obtain qualified review.

This section maps **regulatory and compliance requirements** to functional and configuration elements 
of the guided reconditioning application. It is written for **EU-based operations** and supports 
auditability, procurement, and quality assurance.

---

## R1. Purpose of This Section

The purpose of this section is to:
- Demonstrate regulatory awareness by design
- Clarify which obligations are supported by the application
- Show how compliance is enforced *systemically*, not through operator knowledge

This section does **not** replace legal advice. It provides **operational translation** of regulatory intent.

---

## R2. Key Applicable EU Regulations & Directives

### R2.1 WEEE Directive (2012/19/EU)

**Intent:**
- Proper collection, treatment, recovery, and environmentally sound disposal of electrical and electronic equipment.

**Application Support:**
- Device classification (recondition / rejected)
- Mandatory escalation of non‑repairable devices
- Traceable routing to recycling or recovery streams
- Immutable records of device outcomes

**Configuration Links:**
- Escalation & Non‑Repairable Rules
- Final Quality Classification Rules
- Data Logging & Traceability

---

### R2.2 CE Conformity (Multiple Directives)

Relevant directives may include:
- Low Voltage Directive (2014/35/EU)
- EMC Directive (2014/30/EU)
- Machinery Directive (2006/42/EC, where applicable)

**Intent:**
- Products placed on the market must meet essential safety and performance requirements.

**Application Support:**
- Visual safety screening prior to energizing devices
- Prohibition of design-altering repairs by non-certified staff
- Automatic rejection or limitation classification when conformity cannot be assured

**Key Principle:**
Reconditioning must **not invalidate original CE conformity**.

---

### R2.3 General Product Safety Regulation (EU) 2023/988

**Intent:**
- Only safe products may be placed on the EU market.

**Application Support:**
- Mandatory safety gates
- Locking of devices with unresolved risks
- Evidence-based quality gates
- Technician or supervisor escalation review within their own organization; unlocking or redirecting requires justification and an audit trail, with safety restrictions still applicable

**Configuration Links:**
- Safety Gate Configuration
- Final Quality Gate

---

## R3. Battery Regulation (EU) 2023/1542

**Intent:**
- Safe handling, removal, and recycling of batteries

**Application Support:**
- Explicit identification of battery presence
- Mandatory battery condition checks
- Prohibition of cell-level battery repair
- Controlled routing of defective batteries to recycling

**Configuration Links:**
- Risk Profile Configuration
- Safety Gate Configuration
- Approved Corrective Actions

---

## R4. Waste & Environmental Compliance

### R4.1 Waste Classification

The application supports waste classification by:
- Distinguishing reusable vs non‑reusable devices
- Recording final disposition decisions
- Preventing informal disposal by operators

### R4.2 ESG & Circular Economy Support

The system provides data to support:
- Reuse rates vs recycling rates
- Device life extension metrics
- Audit-ready sustainability reporting

---

## R5. Operator Safety & Employer Obligations

Relevant framework:
- EU Occupational Safety & Health Directives

**Application Support:**
- Hard safety stops instead of warnings
- No reliance on operator technical judgment
- Clear physical handling instructions

Compliance is achieved by **system design**, not by operator competence.

---

## R6. Compliance-by-Design Mapping Table

| Regulatory Intent | System Mechanism | Operator Responsibility |
|------------------|------------------|-------------------------|
| Prevent unsafe products | Safety gates & locks | Observe & report only |
| Ensure traceability | Automatic logging | None |
| Prevent unauthorized repair | Restricted corrective actions | Follow instructions |
| Proper waste handling | Escalation & routing rules | Physical transfer only |

---

## R7. Audit & Evidence Support

The application shall provide:
- Immutable audit trails
- Photo-based evidence
- Supervisor override justifications
- Versioned configuration records

This supports:
- Regulatory inspections
- Customer due diligence
- Certification audits

---

## R8. Regulatory Design Rule

> **Regulatory compliance must be achieved through system constraints, not human memory or training.**

If compliance depends on an operator remembering a regulation, the design is non‑compliant.

---

## R9. Extension Points

This section can be extended with:
- National transpositions (e.g. NL implementation details)
- Retailer-specific acceptance criteria
- Certification schemes (e.g. refurbished labels)

---

_End of Regulatory & Compliance Mapping_
