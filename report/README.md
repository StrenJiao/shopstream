# Design report

The submitted report is `ShopStream-Design-Report.pdf` (17 pages). The editable source is
`ShopStream-Design-Report.docx`; the Markdown source and diagram scripts are kept in this
folder so the report can be regenerated.

Before submitting:

1. Replace `[Your name]`, `[your code]` and `[your-username]` on the cover of the DOCX
   (search for the brackets in Word).
2. Run the Docker Compose environment and insert the screenshots listed in Appendix D.
3. Export the DOCX to PDF again and replace the PDF.

To rebuild the DOCX and PDF from the Markdown source:

```bash
python build_report.py
```

The diagrams are already included. `make_architecture.py` regenerates the deployment figure;
the order-flow figure is delivered as `order-flow.png`.
