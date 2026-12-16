# Referência SunPKCS11

Documentação de referência para o arquivo de configuração gerado pelo plugin
em `${app.home}/certificado-digital/pkcs11/pkcs11-<driver>.cfg`.

O plugin usa `Security.getProvider("SunPKCS11").configure(<arquivo>)` e registra
o `Provider` retornado apenas durante a operação, removendo-o de `Security` em
`close()`/descarte.

## Atributos do arquivo de configuração

Referência histórica: JDK PKCS#11 Reference Guide, Tabela 5-1 (atributos do
arquivo de configuração do provedor PKCS#11).

| Atributo | Descrição |
| --- | --- |
| `name` | Sufixo do nome da instância do provedor; o provedor resultante é `SunPKCS11-<name>`. O plugin gera `CertificadoDigital_<id-do-driver>`. |
| `library` | Caminho completo da biblioteca PKCS#11 (`.so`, `.dll` ou `.dylib`). |
| `slot` | ID de slot ao qual o provedor será associado. Quando preenchido, prevalece sobre `slotListIndex`. |
| `slotListIndex` | Índice do slot na lista retornada por `C_GetSlotList` (0 = primeiro slot). Padrão: `0`. No máximo um entre `slot` e `slotListIndex`. |
| `description` | Descrição retornada por `Provider.getInfo()`. |
| `showInfo` | (`false` por padrão) Exibe informações do provedor na inicialização. |
| `handleStartupErrors` | `ignoreAll`, `ignoreMissingLibrary` ou `halt` (`halt` por padrão). |
| `attributes` | Atributos PKCS#11 adicionais aplicados ao criar objetos-chave. |
| `enabledMechanisms` | Lista entre chaves de mecanismos PKCS#11 habilitados. |
| `disabledMechanisms` | Lista entre chaves de mecanismos PKCS#11 desabilitados. Não pode ser usado junto com `enabledMechanisms`. |
| `allowSingleThreadedModules` | (`true` por padrão) Permite módulos que suportam apenas acesso de thread única. |
| `explicitCancel` | (`true` por padrão) Exige cancelamento explícito das operações. |
| `functionList` | Nome da função C que retorna a lista de funções (padrão `C_GetFunctionList`). |
| `keyStoreCompatibilityMode` | (`true` por padrão) Modo mais tolerante do `P11Keystore`. |
| `insertionCheckInterval` | Intervalo em milissegundos (mínimo 100) para verificar inserção de token. |
| `nssArgs` | Argumentos especiais do token soft do NSS. |
| `nssDbMode` | Modo do banco NSS (`nssDbMode` e opções relacionadas). |
| `nssLibraryDirectory` | Diretório das bibliotecas NSS. |
| `nssModule` | Módulo NSS (`nssModule`). |
| `nssNetscapeDbWorkaround` | Compatibilidade com banco Netscape. |
| `nssOptimizeSpace` | Otimização de espaço do NSS. |
| `nssSecmodDirectory` | Diretório secmod do NSS. |
| `nssUseSecmod` | Usa secmod do NSS. |
| `omitInitialize` | (`false` por padrão) Omite `C_Initialize()`. |
| `useEcX963Encoding` | (`false` por padrão) Usa codificação X9.63 para pontos EC. |

## Exemplo gerado

```ini
name = CertificadoDigital_1
library = /usr/lib/libeToken.so
slotListIndex = 0
```

Quando `pkcs11.slot` está preenchido nas configurações globais:

```ini
name = CertificadoDigital_1
library = /usr/lib/libeToken.so
slot = 7
```

## Bibliotecas conhecidas

O arquivo `src/main/resources/drivers-pkcs11.properties` contém candidatos
conhecidos para Windows, Linux e macOS. A descoberta é executada sob demanda
(ou ao abrir a tela, conforme `a3.descobertaAutomatica`), nunca no carregamento
da classe. Caminhos inexistentes são ignorados e o usuário pode cadastrar
qualquer biblioteca manualmente na aba **Dispositivos/Certificados**.

No Linux, dependendo da distribuição/token, pode ser necessário instalar o
pacote `opensc-pkcs11` ou ajustar `LD_LIBRARY_PATH` para as bibliotecas
dependentes do driver. No Windows, os caminhos usam `${SystemRoot}/System32`.
