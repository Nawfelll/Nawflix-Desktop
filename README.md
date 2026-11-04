# Nawflix Desktop

Nawflix Desktop est une version Windows expérimentale de Nawflix. Elle utilise le code de [Nuvio Desktop](https://github.com/NuvioMedia/NuvioDesktop) de NuvioMedia et de ses contributeurs. Nawflix est un fork indépendant, maintenu par Nawfel, sans affiliation officielle avec NuvioMedia.

La version Windows utilise l'interface et les fonctions de Nuvio Desktop comme base. Elle est encore en **alpha** : certaines fonctions peuvent changer ou présenter des défauts. Elle ne reprend pas à l'identique l'interface Android TV de Nawflix.

## Installation Windows

Téléchargez le fichier `Nawflix-Windows-x64-0.1.0-alpha.msi` dans les [Releases](https://github.com/Nawfelll/Nawflix-Desktop/releases), puis lancez-le. Windows peut afficher un avertissement pour un installateur non signé. Les données de Nawflix Desktop sont stockées dans un dossier distinct de celles de Nuvio Desktop.

## Compilation

Le projet utilise Kotlin Multiplatform et Compose Desktop. Sous Windows, la compilation de l'installateur exige un JDK 17, Visual Studio C++ Build Tools, le SDK WebView2 et le runtime libmpv fourni par Git LFS. Le workflow GitHub Actions `nawflix-windows.yml` décrit la compilation reproductible.

Les paramètres d'authentification sont lus depuis `local.properties` au moment de la compilation. Ce fichier n'est pas publié. Les autres intégrations facultatives demandent leurs propres identifiants.

## Crédits et licence

Nawflix Desktop conserve la licence [GNU GPL v3](LICENSE) du projet d'origine. Les avis de licence et les crédits de NuvioMedia et des dépendances restent dans le code et l'application. Le code source modifié de chaque installateur Nawflix est disponible sous le tag de sa release.

Ce logiciel est un client : il n'héberge ni contenu vidéo ni extension. Utilisez uniquement des sources auxquelles vous avez accès légalement.
