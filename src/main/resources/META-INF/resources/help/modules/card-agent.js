export default {
    id: 'card-agent',
    title: 'Créer une carte',
    summary: 'De la phrase japonaise à la carte relue et ajoutée dans Anki.',
    tutorial: [
        {
            title: 'Bienvenue dans Anki Card Agent',
            description: 'Ce parcours utilise une phrase et des résultats d’exemple locaux et déterministes. Vous pouvez avancer librement ; aucun appel à l’IA ni aucun envoi à Anki ne sera effectué.',
        },
        {
            demoStage: 'sentence',
            target: '#sentence',
            title: 'Saisir une phrase japonaise',
            description: 'Collez ou saisissez une phrase courte en japonais. Elle servira d’exemple pour la carte.',
        },
        {
            demoStage: 'sentence',
            target: '#analyze-btn',
            title: 'Analyser la phrase',
            description: 'L’analyse découpe la phrase en mots. Survolez les mots pour voir leur lecture ; un double-clic ajoutera ensuite un mot à la liste de vocabulaire.',
        },
        {
            demoStage: 'analyzed',
            target: '#grammar-section',
            title: 'Préciser la grammaire',
            description: 'Après l’analyse, indiquez le point de grammaire que vous voulez étudier, ou cochez « Pas de point de grammaire » si la phrase n’en contient pas.',
        },
        {
            demoStage: 'analyzed',
            target: '#vocab-section',
            title: 'Choisir le vocabulaire',
            description: 'Après l’analyse, double-cliquez sur un mot de la phrase ou ajoutez-le manuellement. Vous pouvez retirer les mots qui ne vous intéressent pas.',
        },
        {
            demoStage: 'analyzed',
            target: '#generate-btn',
            title: 'Générer la carte',
            description: 'La génération prépare la traduction, le vocabulaire et, si un point est indiqué, son explication grammaticale.',
        },
        {
            demoStage: 'generated',
            target: '#result-section',
            title: 'Relire et corriger',
            description: 'Relisez l’exemple de traduction, de grammaire et de vocabulaire. Dans le parcours normal, vous pouvez aussi modifier les contenus et ajouter une image facultative.',
        },
        {
            demoStage: 'generated',
            target: '#result-content .btn-inline-edit',
            title: 'Corriger avec les crayons',
            description: 'Les icônes de crayon à côté de la traduction, de la grammaire et des mots ouvrent leurs éditeurs. Validez ou annulez chaque correction.',
        },
        {
            demoStage: 'generated',
            target: '#send-anki-btn',
            title: 'Envoyer la carte dans Anki',
            description: 'Cette carte d’exemple ne peut pas être envoyée à Anki. Dans le parcours normal, vérifiez vos contenus puis cliquez sur Envoyer à Anki ; après l’ajout, Nouvelle carte permet de recommencer.',
        },
    ],
    guide: [
        {
            title: 'Avant de commencer',
            blocks: [
                { type: 'paragraph', text: 'Anki Card Agent crée des cartes pour apprendre le japonais. Pour envoyer une carte, Anki Desktop et l’extension AnkiConnect Plus doivent être installés et ouverts sur l’ordinateur utilisé.' },
                { type: 'link', text: 'Télécharger Anki Desktop', href: 'https://apps.ankiweb.net/' },
                { type: 'link', text: 'Installer AnkiConnect Plus', href: 'https://ankiweb.net/shared/info/2036732292' },
                { type: 'list', items: [
                    'Installez Anki Desktop.',
                    'Dans Anki, installez l’extension AnkiConnect Plus (code 2036732292), puis redémarrez Anki.',
                    'L’application doit être autorisée à communiquer avec AnkiConnect Plus grâce à son origine web.',
                ] },
            ],
        },
        {
            title: 'Autoriser la connexion à Anki',
            blocks: [
                { type: 'paragraph', text: 'Dans Anki, ouvrez Outils → Extensions → AnkiConnect Plus → Config. Ajoutez l’origine de l’application à webCorsOriginList. Une origine comprend le protocole, le nom d’hôte et éventuellement le port, mais pas de chemin.' },
                { type: 'code', text: '"webCorsOriginList": [\n    "https://anki.chelonix.org"\n]' },
                { type: 'paragraph', text: 'Gardez uniquement les origines dont vous avez besoin et ajoutez l’origine exacte si vous utilisez un autre domaine. Enregistrez la configuration et redémarrez Anki. Anki doit rester ouvert lorsque vous envoyez une carte.' },
            ],
        },
        {
            title: 'Préparer le type de note et le deck',
            blocks: [
                { type: 'paragraph', text: 'Au premier accès, si le type de note nécessaire n’existe pas, l’application propose de le créer dans Anki. Vous pouvez aussi ouvrir le menu de votre compte en haut à droite, puis Configuration, pour choisir le deck, créer le type de note ou mettre à jour ses templates.' },
                { type: 'paragraph', text: 'Le type de note créé contient les champs nécessaires à la phrase, sa version avec furigana, la traduction, l’image éventuelle, la grammaire et le vocabulaire. Une fenêtre peut proposer la mise à jour des templates lorsqu’une nouvelle version est disponible.' },
            ],
        },
        {
            title: 'Créer et envoyer une carte',
            blocks: [
                { type: 'list', items: [
                    'Saisissez une phrase japonaise, puis cliquez sur Analyser.',
                    'Survolez les mots analysés pour consulter leur lecture. Double-cliquez sur un mot pour l’ajouter au vocabulaire, ou saisissez-le manuellement.',
                    'Indiquez un point de grammaire ou cochez l’option signalant qu’il n’y en a pas.',
                    'Cliquez sur Générer la carte, puis relisez et corrigez la traduction, la grammaire ou les éléments de vocabulaire.',
                    'Facultatif : ajoutez une image JPEG, PNG ou WebP depuis l’aperçu, par glisser-déposer ou par collage.',
                    'Cliquez sur Envoyer à Anki. Après confirmation, utilisez Nouvelle carte pour repartir d’une phrase vide.',
                ] },
                { type: 'paragraph', text: 'La génération par IA peut produire des résultats imparfaits : vérifiez toujours le contenu avant de l’envoyer.' },
            ],
        },
        {
            title: 'En cas de problème de connexion',
            blocks: [
                { type: 'list', items: [
                    'Vérifiez qu’Anki Desktop est ouvert et qu’AnkiConnect Plus est installé.',
                    'Vérifiez que webCorsOriginList contient l’origine exacte affichée dans la barre d’adresse.',
                    'Après une modification de la configuration AnkiConnect Plus, redémarrez Anki.',
                    'Si le deck ou le type de note n’est pas prêt, ouvrez Configuration dans l’application.',
                ] },
            ],
        },
    ],
};
