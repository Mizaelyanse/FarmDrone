# Regras do R8 (versão da loja).

# Os nomes dos enums são gravados nos dados (status da OS, papel, forma de pagamento...).
# Se o R8 trocasse esses nomes, dados salvos por uma versão não seriam lidos pela outra.
-keepclassmembernames enum com.syncrodrone.app.** { <fields>; }
