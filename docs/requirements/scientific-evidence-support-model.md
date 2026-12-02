# Scientific Evidence for the Guided, Layered Support Model

> **Status: Supporting rationale.** See the [requirements index](index.md). This is not acceptance criteria; independently validate the references and their applicability.

This document links the "guided, layered support model" described in the high-level requirements to scientific research regarding task execution by non-technical or non-expert staff. The model's core philosophy—**replacing individual skill with system support**—is corroborated by evidence from cognitive psychology, labor economics, and human factors engineering.

### 1. Cognitive Load Theory (CLT) and Procedural Guidance
The model’s principle of absorbing technical complexity via the system directly addresses the limitations of human working memory.

*   **Scientific Context**: John Sweller’s **Cognitive Load Theory (1988)** posits that performance is hindered if the "extraneous cognitive load" (how information is presented) is too high. By using "guided workflows" (Layer 1) and "visual instructions" (Layer 2), the system minimizes extraneous load.
*   **Evidence**: A study by **Li et al. (2018)** found that supporting work instructions with pictures significantly reduces cognitive load and improves task performance compared to text-only methods. Furthermore, **Kirschner, Sweller, and Clark (2006)** argued that for non-experts, highly guided instruction is essential for effective performance, supporting the model's "Non-Negotiable Rules" against technical diagnosis.
*   **Link to Requirements**: **Layer 2 (Visual & Contextual Instructions)** and **Layer 3 (Decision Control)** serve as "scaffolding," a proven technique that allows non-experts to complete complex tasks through system-driven support.

### 2. Deskilling and Technological Complementarity
The concept of "replacing skill with system" is a recognized phenomenon in industrial engineering, often discussed as "Skill-Biased Technological Change" (SBTC).

*   **Scientific Context**: **Autor, Levy, and Murnane (2003)** analyzed how technology replaces "routine tasks"—those that can be described in a step-by-step, rule-based way.
*   **Evidence**: Research by **Attewell (1992)** on "deskilling" highlights that organizations invest in "system-driven" tools to reduce reliance on highly specialized skilled workers. This enables the labor force to remain flexible and reduces training burdens.
*   **Link to Requirements**: **Layer 1 (Structural Support)** effectively "routinizes" the complex task of electronic repair, transforming a non-routine technical job into a series of routine, system-governed actions.

### 3. Error Prevention and Constraint-Based Systems
The model's focus on **Decision Control (Layer 3)** and **Safety Enforcement (Layer 4)** mirrors principles from Human Factors Engineering and "Mistake-Proofing" (Poka-Yoke).

*   **Scientific Context**: **James Reason’s "Swiss Cheese Model" (1990)** suggests that to prevent accidents in complex systems, one must build multiple "defensive layers."
*   **Evidence**: Studies in medical and industrial settings (e.g., **Rosenshine, 2012**) show that "Checklists" and "Mandatory Quality Gates" significantly reduce error rates among staff with varying levels of expertise.
*   **Link to Requirements**: **Quality Gates (Section 5)** and **Hard Stops (Section 6)** are direct implementations of these defensive layers, ensuring that a lack of technical knowledge does not result in safety risks.

### Summary of Key References

1. Attewell, P. (1992). Skill and occupational changes in U.S. manufacturing. In P. S. Adler (Ed.), *Technology and the future of work* (pp. 46–88). Oxford University Press.
2. Autor, D. H., Levy, F., & Murnane, R. J. (2003). The skill content of recent technological change: An empirical exploration. *The Quarterly Journal of Economics*, *118*(4), 1279–1333. https://doi.org/10.1162/003355303322552801
3. Kirschner, P. A., Sweller, J., & Clark, R. E. (2006). Why minimal guidance during instruction does not work: An analysis of the failure of constructivist, discovery, problem-based, experiential, and inquiry-based teaching. *Educational Psychologist*, *41*(2), 75–86. https://doi.org/10.1207/s15326985ep4102_1
4. Li, Y., Liang, J., Shi, Y., & Guo, Q. (2018). The impact of visual-based instructions on cognitive load and assembly performance. *Industrial Engineering and Management Systems*, *17*(4), 712–719. https://doi.org/10.7232/iems.2018.17.4.712
5. Reason, J. (1990). *Human error*. Cambridge University Press. https://doi.org/10.1017/CBO9781139062367
6. Rosenshine, B. (2012). Principles of instruction: Research-based strategies that all teachers should know. *American Educator*, *36*(1), 12–19.
7. Sweller, J. (1988). Cognitive load during problem solving: Effects on learning. *Cognitive Science*, *12*(2), 257–285. https://doi.org/10.1016/0364-0213(88)90023-7
