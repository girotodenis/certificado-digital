# Serviço REST do plugin Certificado Digital

Servidor HTTP(S) local, embutido no plugin (`com.sun.net.httpserver`), para
assinar e validar arquivos com os certificados gerenciados pelo NexusMod.

- Implementado sem dependências externas adicionais (apenas o JDK).
- Desativado por padrão; inicia pelo botão **Iniciar** da aba
  **Serviço / Certificado HTTPS** do painel flutuante (ícone no rodapé) ou com
  `servico.habilitado=true`.
- Padrão: `https://127.0.0.1:4568` (loopback + HTTPS).
- O plugin assina **o conteúdo do arquivo** gerando CMS/PKCS#7 (`.p7m`/`.p7s`).
  Não há compatibilidade legada com os endpoints do ePol que assinam hash puro
  (`/api/assinaturas/hash*`) nem WebSocket.

## Pré-requisitos

1. Instale e abra o plugin no NexusMod.
2. Clique no ícone de **Certificado Digital** no rodapé e, na aba
   **Dispositivos/Certificados**, desbloqueie o certificado que será usado
   (A1/A3/Windows-MY). A senha/PIN fica apenas em memória na sessão do plugin.
3. Na aba **Serviço / Certificado HTTPS** do mesmo painel, inicie o serviço e,
   se necessário, ajuste porta, host/bind e certificado HTTPS.

Alternativa para credencial por requisição (uso excepcional): habilite
`servico.credencial.requisicao=true` e envie `X-Certificado-Credencial` por
HTTPS. A senha nunca é persistida nem logada.

## Endpoints

| Método | Rota | Auth | Corpo / parâmetros |
| --- | --- | --- | --- |
| GET | `/api/health` | não | — |
| GET | `/api/servico` | token* | — |
| GET | `/api/certificados` | token* | — |
| GET | `/api/certificados/atual` | token* | — |
| POST | `/api/assinaturas/documento` | token* | binário (`application/octet-stream`) ou `multipart/form-data` |
| POST | `/api/assinaturas/documentos` | token* | `multipart/form-data` com múltiplos arquivos |
| POST | `/api/assinaturas/validacao` | token* | binário (`.p7m`) ou `multipart/form-data` |

`*` Quando `servico.token` está preenchido, envie `X-API-Key: <token>` ou
`Authorization: Bearer <token>`. Com token vazio não há autenticação (use
somente em loopback).

### Parâmetros de assinatura

Podem ir na query string, em campos de texto do multipart ou nos headers
indicados:

| Parâmetro | Header | Descrição |
| --- | --- | --- |
| `certificadoId` | `X-Certificado-Id` | `a1:<id>`, `a3:<id>` ou `windows-my`; vazio usa `servico.certificado` ou a sessão |
| `alias` | `X-Certificado-Alias` | Alias opcional do certificado |
| `nomeArquivo` | — | Nome lógico do arquivo (padrão `documento.bin`) |
| `gerarAnexada` | — | `true`/`false` (padrão das configurações) |
| `gerarDestacada` | — | `true`/`false` (padrão das configurações) |
| `algoritmo` | — | Algoritmo CMS (padrão das configurações) |
| `incluirCadeia` | — | `true`/`false` |
| `bloquearCertificadoVencido` | — | `true`/`false` |
| `formato` | — | `p7m` ou `p7s` para resposta binária (em vez de JSON) |
| `nomeArquivo` | — | Nome do arquivo no multipart ou na query |

### Respostas

- JSON de assinatura: `ResultadoAssinatura` com `ok`, `geradoEm`, `arquivo`
  (tamanho/SHA-256/SHA-512), `certificado`, `assinaturas[]` (formato, tipo,
  algoritmo, arquivo, tamanho, SHA-256, `incluiCadeia`, `base64`) e `erros[]`.
- Com `formato=p7m|p7s`: bytes CMS com `Content-Type`
  `application/pkcs7-mime`/`application/pkcs7-signature` e
  `Content-Disposition`.
- Validação: `ResultadoValidacao` (`valido`, `tipo`, `arquivo`,
  `assinaturas[]`, `erros[]`).
- Erros: `{"ok":false,"codigo":"...","erro":"..."}` com códigos HTTP
  `400` (entrada inválida), `401` (token), `403` (CORS), `404` (rota/certificado
  não encontrado), `409` (certificado bloqueado/sessão), `413` (corpo grande),
  `415` (Content-Type), `503` (ocupado) e `500` (falha interna). Mensagens são
  sanitizadas; senha/PIN e conteúdo não são logados.

## Exemplos com curl

> `-k` aceita o certificado autoassinado. Para evitar `-k`, exporte o
> certificado público no painel **Serviço / Certificado HTTPS** (ou use um
> certificado importado confiável).

```bash
BASE="https://127.0.0.1:4568"

# Health (sem token)
curl -k "$BASE/api/health"

# Status detalhado (com token, se configurado)
curl -k -H "X-API-Key: $TOKEN" "$BASE/api/servico"

# Certificados registrados e certificado atual da sessão
curl -k -H "X-API-Key: $TOKEN" "$BASE/api/certificados"
curl -k -H "X-API-Key: $TOKEN" "$BASE/api/certificados/atual"

# Assinar arquivo (JSON com base64 de .p7m e .p7s)
curl -k -X POST \
  -H "Content-Type: application/octet-stream" \
  --data-binary @contrato.pdf \
  "$BASE/api/assinaturas/documento?nomeArquivo=contrato.pdf&certificadoId=a1:1"

# Assinar e baixar apenas o .p7m (binário)
curl -k -X POST \
  -H "Content-Type: application/octet-stream" \
  --data-binary @contrato.pdf \
  -o contrato.pdf.p7m \
  "$BASE/api/assinaturas/documento?nomeArquivo=contrato.pdf&certificadoId=a1:1&formato=p7m"

# Assinar via multipart (campo "arquivo")
curl -k -X POST \
  -F "certificadoId=a1:1" \
  -F "gerarAnexada=true" \
  -F "gerarDestacada=true" \
  -F "arquivo=@contrato.pdf" \
  "$BASE/api/assinaturas/documento"

# Lote síncrono (vários arquivos no multipart)
curl -k -X POST \
  -F "certificadoId=a1:1" \
  -F "arquivo=@a.pdf" \
  -F "arquivo=@b.pdf" \
  "$BASE/api/assinaturas/documentos"

# Validar .p7m anexado
curl -k -X POST \
  -H "Content-Type: application/octet-stream" \
  --data-binary @contrato.pdf.p7m \
  "$BASE/api/assinaturas/validacao"

# Validar .p7s destacado (original + assinatura)
curl -k -X POST \
  -F "tipo=DETACHED" \
  -F "conteudo=@contrato.pdf" \
  -F "assinatura=@contrato.pdf.p7s" \
  "$BASE/api/assinaturas/validacao"
```

Credencial por requisição (somente se `servico.credencial.requisicao=true`):

```bash
curl -k -X POST \
  -H "Content-Type: application/octet-stream" \
  -H "X-Certificado-Credencial: $SENHA_OU_PIN" \
  --data-binary @contrato.pdf \
  "$BASE/api/assinaturas/documento?certificadoId=a1:1&nomeArquivo=contrato.pdf"
```

## Certificado HTTPS

Na aba **Serviço / Certificado HTTPS → Certificado HTTPS** do painel
flutuante:

- **Gerar novo autoassinado**: RSA 2048, válido por 365 dias, SAN
  `localhost`, `127.0.0.1` e `::1`.
- **Importar certificado...**: aceita `.p12`/`.pfx`/`.jks` com chave privada; a
  senha digitada não é persistida (o keystore é convertido para uma cópia
  gerenciada em `${app.home}/certificado-digital/https/keystore.p12` com senha
  aleatória restrita).
- **Aplicar/Recarregar**: reinicia o listener com o certificado atual.
- **Exportar certificado público...**: grava o certificado em PEM (somente
  parte pública).
- O painel mostra subject, emissor, validade, dias restantes, fingerprint
  SHA-256, SANs e situação (válido/expirando/vencido).

Senhas de keystore e chaves privadas nunca são exibidas ou logadas.

## Segurança e limites

- Bind padrão em `127.0.0.1`; HTTP só é permitido em loopback e requer
  configuração explícita.
- TLS 1.2/1.3; HTTPS obrigatório fora do loopback.
- Token opcional via `X-API-Key`/`Authorization: Bearer` (comparação em tempo
  constante); gere/rotacione no painel.
- CORS apenas para origens configuradas em `servico.origens` (vazio = sem
  acesso cross-origin de navegador).
- Limite de corpo configurável (`servico.maxUploadMb`, padrão 50 MB) e
  timeout de operação (`servico.timeoutSegundos`).
- Assinaturas serializadas por lock compartilhado com a UI (evita uso
  simultâneo do token/PIN).
- Start/stop/restart e troca do certificado HTTPS são feitos apenas no painel
  do NexusMod; o serviço é encerrado no descarte/unload do plugin.
- O plugin compartilha a JVM do NexusMod: a aba de diagnóstico mostra memória,
  RSS, threads e CPU da JVM/processo (não há isolamento por serviço).
