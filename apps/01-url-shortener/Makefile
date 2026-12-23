.PHONY: up down smoke test-domain k8s-images k8s-deploy k8s-forward
up:
	docker compose up -d --build
down:
	docker compose down
smoke:
	python3 tests/smoke.py
test-domain:
	bash tests/domain-check.sh
k8s-images:
	docker build -t url-shortener-api:0.1.0 backend
	docker build -t url-shortener-ui:0.1.0 frontend
	kind load docker-image url-shortener-api:0.1.0 url-shortener-ui:0.1.0 --name system-design-lab
k8s-deploy:
	kubectl apply -k k8s
	kubectl -n url-shortener rollout status statefulset/postgres --timeout=180s
	kubectl -n url-shortener rollout status deployment/api --timeout=240s
	kubectl -n url-shortener rollout status deployment/ui --timeout=180s
k8s-forward:
	kubectl -n url-shortener port-forward svc/ui 8080:8080
