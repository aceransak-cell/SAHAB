# SAHAB Academic References

This file records the public educational references used to check the offline academic helpers. The app does not fetch these pages at runtime.

## Unit conversion and SI

- NIST, *Metric Conversion Card*, Special Publication 365 (2024): https://nvlpubs.nist.gov/nistpubs/SpecialPublications/NIST.SP.365-2024.pdf
  - Used to cross-check common metric/customary conversion factors and exact temperature conversion relationships.
- NIST, *Handbook 130*, Appendix B: https://www.nist.gov/system/files/documents/2022/12/29/2023%20NIST%20HB130.pdf
  - Used as a secondary reference for exact and rounded customary-to-SI factors.

## Chemical equation balancing

- OpenStax, *Chemistry: Atoms First 2e*, Section 7.1, “Writing and Balancing Chemical Equations”: https://openstax.org/books/chemistry-atoms-first-2e/pages/7-1-writing-and-balancing-chemical-equations
  - Establishes reactant/product notation, conservation of matter, and smallest whole-number coefficients.
- OpenStax, *Chemistry 2e*, Section 4.1: https://openstax.org/books/chemistry-2e/pages/4-1-writing-and-balancing-chemical-equations
  - Cross-checks the worked balancing method and common classroom examples.

## Scope and limitations

- Unit conversions are deterministic and limited to the units explicitly listed in `UnitAwareCalculator`.
- Equation balancing is limited to the explicit allowlist in `ChemicalEquationBalancer`; it is not a general reaction predictor and does not infer products.
- The academic library remains a small offline foundation. It does not replace a complete textbook, laboratory safety guidance, or expert verification.
