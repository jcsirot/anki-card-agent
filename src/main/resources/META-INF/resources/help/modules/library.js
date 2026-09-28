export default {
    id: 'library',
    title: 'Bibliothèque et lecteur',
    summary: 'Importez vos textes japonais, retrouvez-les et lisez-les avec des outils d’analyse.',
    tutorial: [
        {
            demoStage: 'file-selected',
            target: '[for="library-file-input"]',
            title: 'Choisir un fichier texte',
            description: 'Le tutoriel prépare un fichier japonais d’exemple pour vous montrer l’importation. Cette simulation ne sélectionne ni n’envoie de vrai fichier.',
        },
        {
            demoStage: 'file-selected',
            target: '#library-title-input',
            title: 'Donner un titre',
            description: 'Le titre proposé est celui que vous pourrez modifier avant d’importer votre texte.',
        },
        {
            demoStage: 'file-selected',
            target: '#library-tags-input',
            title: 'Organiser avec des tags',
            description: 'Les tags sont facultatifs et séparés par des virgules. Ils vous aideront à retrouver vos textes.',
        },
        {
            demoStage: 'file-selected',
            target: '#library-import-btn',
            title: 'Importer le texte',
            description: 'Dans l’application, ce bouton enregistre le texte. Ici, son action est simulée localement : aucun document n’est envoyé ni ajouté à votre bibliothèque réelle.',
        },
        {
            demoStage: 'imported',
            target: '#library-list',
            title: 'Retrouver le texte ajouté',
            description: 'Le texte d’exemple apparaît dans Mes textes comme après un import. Il n’existe que pendant ce tutoriel et sera retiré à la fin.',
        },
        {
            demoStage: 'imported',
            target: '#library-list .library-open-btn',
            title: 'Ouvrir le texte',
            description: 'Cliquez sur Lire, ou passez à l’étape suivante, pour ouvrir l’exemple dans son onglet de lecture dédié.',
        },
        {
            demoStage: 'reader',
            target: '#reader-settings-btn',
            title: 'Adapter la lecture',
            description: 'Le lecteur affiche trois paragraphes d’exemple préparés localement. Les paramètres permettent de changer la taille et la police, d’activer le furigana et de passer en lecture verticale.',
        },
        {
            demoStage: 'reader',
            target: '.reader-token[data-base-form="図書館"]',
            targetFirstOnly: true,
            title: 'Consulter un mot',
            description: 'Cliquez sur 図書館 pour voir sa définition d’exemple, sans requête au dictionnaire. La lecture réelle analyse votre texte et permet aussi de consulter ses mots.',
        },
        {
            demoStage: 'reader',
            title: 'À vous de jouer',
            description: 'À la fermeture du tutoriel, le texte et son onglet d’exemple disparaissent. Vos textes et vos réglages antérieurs sont conservés.',
        },
    ],
    guide: [
        {
            title: 'Importer un texte',
            blocks: [
                { type: 'paragraph', text: 'Ouvrez l’onglet Bibliothèque. Sélectionnez un fichier texte .txt encodé en texte brut ; sa taille ne doit pas dépasser 1 Mo.' },
                { type: 'list', items: [
                    'Le titre est facultatif et reprend par défaut le nom du fichier.',
                    'Les tags sont facultatifs ; séparez-les par des virgules.',
                    'Cliquez sur Importer pour enregistrer le texte dans votre bibliothèque personnelle.',
                ] },
            ],
        },
        {
            title: 'Lire et retrouver ses textes',
            blocks: [
                { type: 'paragraph', text: 'La section Mes textes liste les documents importés et leurs tags. Cliquez sur Lire pour ouvrir un texte dans un onglet de lecteur dédié. Fermer cet onglet ne supprime pas le document ; utilisez le bouton de suppression dans la bibliothèque pour le retirer.' },
                { type: 'paragraph', text: 'Le lecteur analyse le texte et présente les phrases avec furigana. Cliquez sur un mot pour rechercher sa définition dans le dictionnaire.' },
            ],
        },
        {
            title: 'Personnaliser le lecteur',
            blocks: [
                { type: 'list', items: [
                    'Utilisez les boutons de page pour parcourir le texte.',
                    'Ouvrez Paramètres pour ajuster la taille et la police du texte.',
                    'Activez ou désactivez le furigana selon vos besoins.',
                    'Activez la lecture verticale pour lire les pages de droite à gauche.',
                    'Les onglets de plusieurs textes restent indépendants et peuvent être fermés séparément.',
                ] },
            ],
        },
    ],
};
