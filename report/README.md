# Design report

The submitted report is `ShopStream-Design-Report.pdf` (19 pages). The editable source is
`ShopStream-Design-Report.docx`; the Markdown source and diagram scripts are kept in this
folder so the report can be regenerated.

The cover is filled for **Jiao Zichen (Neptun: VR0PCL)** and
`https://github.com/StrenJiao/shopstream`.

Five real screenshots from the Compose run are already inserted: Eureka, `docker compose ps`
and Kafka topics, Elasticsearch and Redis, notification/gateway output, and the Postman
confirmed-order response.

To rebuild the DOCX and PDF from the Markdown source:

```bash
python build_report.py
```

The diagrams are already included. `make_architecture.py` regenerates the deployment figure;
the order-flow figure is delivered as `order-flow.png`.
