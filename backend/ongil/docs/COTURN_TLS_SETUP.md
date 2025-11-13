# COTURN TLS (TURNS) 설정 가이드

## 🔒 왜 TURNS가 필요한가?

**HTTPS 페이지 (https://staging.on-gil.co.kr)** 에서는:
- 보안상 `turn:` (plain) 연결이 차단될 수 있음
- 특히 iOS, Safari, 모바일 네트워크, 회사 방화벽 등에서 자주 발생
- **`turns:` (TLS TURN)** 을 사용하면 HTTPS처럼 암호화되어 통과 가능

---

## 📋 1단계: SSL/TLS 인증서 준비

### Option A: Let's Encrypt (무료, 권장)

coturn 서버 (43.201.195.106)에서 실행:

```bash
# Certbot 설치 (Ubuntu/Debian)
sudo apt update
sudo apt install certbot -y

# 도메인이 있는 경우 (예: turn.on-gil.co.kr)
sudo certbot certonly --standalone -d turn.on-gil.co.kr

# IP만 있는 경우 (자체 서명 인증서 생성)
# 이 경우 브라우저 경고가 발생할 수 있지만 TURN은 작동함
sudo openssl req -x509 -newkey rsa:4096 -keyout /etc/coturn/private/turn_server_pkey.pem \
  -out /etc/coturn/certs/turn_server_cert.pem -days 365 -nodes \
  -subj "/C=KR/ST=Seoul/L=Seoul/O=Ongil/CN=43.201.195.106"
```

### Option B: 자체 서명 인증서 (테스트용)

```bash
# 디렉토리 생성
sudo mkdir -p /etc/coturn/certs /etc/coturn/private

# 인증서 생성
sudo openssl req -x509 -newkey rsa:4096 \
  -keyout /etc/coturn/private/turn_server_pkey.pem \
  -out /etc/coturn/certs/turn_server_cert.pem \
  -days 365 -nodes \
  -subj "/C=KR/ST=Seoul/L=Seoul/O=Ongil/CN=43.201.195.106"

# 권한 설정
sudo chmod 644 /etc/coturn/certs/turn_server_cert.pem
sudo chmod 600 /etc/coturn/private/turn_server_pkey.pem
sudo chown turnserver:turnserver /etc/coturn/certs/turn_server_cert.pem
sudo chown turnserver:turnserver /etc/coturn/private/turn_server_pkey.pem
```

---

## 📝 2단계: turnserver.conf 수정

`/etc/turnserver.conf` 파일을 다음과 같이 수정:

```bash
# === Basic Listening Settings ===
listening-port=3478
tls-listening-port=5349         # ⭐ TLS 포트 추가
listening-ip=0.0.0.0

# === IP Settings ===
external-ip=43.201.195.106/172.31.45.62

# === Relay Port Range ===
min-port=49152
max-port=65535

# === Authentication Settings ===
use-auth-secret
static-auth-secret=A6BD47D478D827C8B49A4DED261E3

# === Realm ===
realm=43.201.195.106

# === TLS Certificate Settings (추가) ===
cert=/etc/coturn/certs/turn_server_cert.pem
pkey=/etc/coturn/private/turn_server_pkey.pem

# Let's Encrypt 사용 시:
# cert=/etc/letsencrypt/live/turn.on-gil.co.kr/fullchain.pem
# pkey=/etc/letsencrypt/live/turn.on-gil.co.kr/privkey.pem

# === Security Settings ===
# no-tls                        # ⚠️ 이 줄 삭제 또는 주석 처리
# no-dtls                       # ⚠️ 이 줄 삭제 또는 주석 처리
no-multicast-peers
no-cli
no-loopback-peers

# === Logging Settings ===
verbose
log-file=/var/log/turnserver/turnserver.log
log-binding

# === Performance Optimization ===
max-bps=0
bps-capacity=0
```

**중요 변경 사항:**
1. ✅ `tls-listening-port=5349` 추가
2. ✅ `cert=` 및 `pkey=` 경로 설정
3. ❌ `no-tls`, `no-dtls` 제거 (TLS 활성화)

---

## 🔄 3단계: coturn 재시작

```bash
# 설정 테스트
sudo turnserver -c /etc/turnserver.conf --test

# coturn 재시작
sudo systemctl restart coturn

# 상태 확인
sudo systemctl status coturn

# 로그 확인
sudo tail -f /var/log/turnserver/turnserver.log
```

**기대되는 로그 출력:**
```
0: Listener address to use: 0.0.0.0:3478
0: Listener address to use: 0.0.0.0:5349 (TLS/DTLS)
0: TLS cipher suite: ...
```

---

## 🔥 4단계: 방화벽 설정

### AWS Security Group

EC2 인스턴스 → 보안 그룹 → 인바운드 규칙:

| 프로토콜 | 포트 범위 | 소스 | 설명 |
|---------|---------|------|------|
| UDP | 3478 | 0.0.0.0/0 | STUN/TURN |
| TCP | 3478 | 0.0.0.0/0 | TURN over TCP |
| **TCP** | **5349** | **0.0.0.0/0** | **TURNS (TLS)** ⭐ |
| UDP | 49152-65535 | 0.0.0.0/0 | Relay media |

### Linux Firewall (UFW)

```bash
sudo ufw allow 3478/tcp
sudo ufw allow 3478/udp
sudo ufw allow 5349/tcp         # ⭐ TURNS 포트
sudo ufw allow 49152:65535/udp
sudo ufw reload
```

---

## ✅ 5단계: TURNS 연결 테스트

### 1. 포트 리스닝 확인

```bash
sudo netstat -tuln | grep -E '3478|5349'
```

**기대 출력:**
```
tcp        0      0 0.0.0.0:3478            0.0.0.0:*               LISTEN
tcp        0      0 0.0.0.0:5349            0.0.0.0:*               LISTEN
udp        0      0 0.0.0.0:3478            0.0.0.0:*
```

### 2. TURNS 연결 테스트 (로컬에서)

```bash
# OpenSSL로 TLS 연결 테스트
openssl s_client -connect 43.201.195.106:5349

# 연결 성공 시 인증서 정보 출력됨
```

### 3. 백엔드 재시작 후 테스트

```bash
# 스테이징 서버에서 애플리케이션 재시작
# Docker Swarm 사용 중이라면:
docker service update --force ongil_api

# 또는 일반 Docker:
docker-compose restart
```

### 4. 브라우저 콘솔 확인

테스트 페이지 (https://staging.on-gil.co.kr/api/test-voip.html) 접속 후:

**기대되는 로그:**
```
✅ TURN 자격증명 획득 성공
   Username: 1763028660:ongil
   Credential: iT7/ZvlZ2d... (28 chars)
   TURN/STUN 서버 목록 (우선순위 순):
      1. [TURNS/TLS] 🔒⭐ turns:43.201.195.106:5349?transport=tcp
      2. [TURN/TCP] ⭐ turn:43.201.195.106:3478?transport=tcp
      3. [TURN/UDP] turn:43.201.195.106:3478?transport=udp
      4. [STUN] stun:43.201.195.106:3478
```

**ICE Candidate 로그:**
```
🧊 ICE Candidate 생성: type=relay, [TCP] ⭐, address=43.201.195.106
   Full: candidate:... typ relay ...
⭐ TURN Relay Candidate 생성 성공! [TCP - TURNS/TLS 사용]
```

---

## 🐛 트러블슈팅

### 문제 1: "TLS handshake failed"

**원인:** 인증서 경로가 잘못됨

**해결:**
```bash
# 인증서 파일 존재 확인
ls -la /etc/coturn/certs/turn_server_cert.pem
ls -la /etc/coturn/private/turn_server_pkey.pem

# 권한 확인
sudo chown turnserver:turnserver /etc/coturn/certs/turn_server_cert.pem
sudo chmod 644 /etc/coturn/certs/turn_server_cert.pem
```

### 문제 2: "port 5349 already in use"

**원인:** 다른 프로세스가 포트 사용 중

**해결:**
```bash
# 포트 사용 프로세스 확인
sudo lsof -i :5349

# coturn 프로세스만 남기고 종료
sudo systemctl stop coturn
sudo killall turnserver
sudo systemctl start coturn
```

### 문제 3: ICE Candidate가 여전히 UDP만 생성됨

**원인:** 브라우저가 TURNS를 시도하지 않음

**확인:**
1. 백엔드 재시작 확인
2. 브라우저 캐시 완전 삭제 (Ctrl+Shift+Delete)
3. 시크릿 모드로 테스트
4. Chrome DevTools → Network → WS 탭에서 TURN credentials API 응답 확인

---

## 📊 성공 확인 체크리스트

- [ ] coturn 로그에 "TLS/DTLS" 리스너 표시됨
- [ ] `netstat -tuln | grep 5349`에서 TCP 5349 LISTEN 확인
- [ ] AWS Security Group에 TCP 5349 허용됨
- [ ] 백엔드 `/api/calls/turn-credentials` 응답에 `turns:...5349` 포함
- [ ] 브라우저 콘솔에 `[TURNS/TLS] 🔒⭐` 로그 표시
- [ ] ICE Candidate에 `typ relay` 생성됨
- [ ] WebRTC Connection State: `connected` 성공

---

## 📌 참고

- coturn 공식 문서: https://github.com/coturn/coturn/wiki/turnserver
- WebRTC TURN 가이드: https://webrtc.org/getting-started/turn-server
- Let's Encrypt: https://letsencrypt.org/
