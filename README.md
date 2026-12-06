# Foto no Tamanho

App Android simples para imprimir fotos **no tamanho exato em milímetros** (ex.: 61 × 61 mm), em etapas:

1. **Fotos** – escolha uma ou mais fotos da galeria
2. **Tamanho** – tamanhos prontos ou medida exata em mm
3. **Modelo** – foto única, várias quadradas ou vários círculos
4. **Folha** – A4, A3, A5, Carta, Ofício ou papel fotográfico (9×13, 10×15, 13×18), com o formato desenhado em proporção
5. **Enquadramento** – arraste e aproxime a foto dentro do formato
6. **Imprimir** – prévia da folha, quantidade, linhas de corte e impressão pelo sistema de impressão do Android

## Instalar

Baixe o APK mais recente: **[FotoNoTamanho.apk](https://github.com/matheush-rm/resize-print/releases/latest/download/FotoNoTamanho.apk)**

No celular, abra o arquivo baixado e permita "instalar apps desconhecidos" quando o Android pedir.

## Como o tamanho exato é garantido

O app gera um PDF com a folha inteira medida em milímetros reais e manda para a impressora pelo sistema de impressão do Android (funciona com o plugin da Epson, HP, Mopria etc.). Na tela de impressão, desative "Ajustar à página"/"Sem margens" se existir.

Se a sua impressora imprimir levemente maior ou menor, use **Ajuste fino do tamanho** na última etapa: imprima a régua de teste, meça a linha de 100 mm e digite o valor. O app guarda a correção.

## Como compilar

Cada envio para a branch `main` gera o APK automaticamente pelo GitHub Actions e atualiza a Release `latest`. Localmente: Android Studio, ou `gradle assembleRelease` (Gradle 8.14, JDK 17).
