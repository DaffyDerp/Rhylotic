package com.daffyderp.rhylotic

/**
 * A chapter of about 3,000 words, written for the writer's pass ([WritersPassDraftTest]): original
 * text (a night ferry out of a harbour town, to sit beside the sample data's ferry timetable), typed
 * into the app the way a novelist would type it on a phone, a paragraph at a time, with straight
 * quotes and double hyphens for the editor to turn into curly quotes and dashes.
 *
 * Each scene is a `#` heading and its paragraphs. A paragraph starting "- " is a list (its items on
 * separate lines), one starting "> " a quote. `{{LINK}}` is where a link to another note is made
 * through the link suggestions, `{{FOOTNOTE}}` where a footnote reference goes.
 */
object DraftChapter {
    const val TITLE = "Slack Water"
    /** The character renamed by find and replace partway through, and the new name. */
    const val OLD_NAME = "Hollis"
    const val NEW_NAME = "Trevanion"
    const val FOOTNOTE = "Check: would Falmouth send the Culdrose helicopter for a sighting this far out, or the one from Newquay?"

    class Scene(val heading: String, val paragraphs: List<String>)

    val scenes = listOf(
        Scene(
            "The quay at ten",
            listOf(
                "The last ferry left Garrow at ten in winter, and by half past nine the quay had emptied of everyone who had somewhere warmer to be. Marit Haldane stood at the head of the slipway with her hands in the pockets of her oilskin and watched the tide come up the weed. It came the way it always came, without hurry, lifting the green hair of the stones one strand at a time until the whole slope seemed to breathe. She had worked the Kittiwake for six winters and she still could not watch it without counting.",
                "Behind her the harbour office kept one window lit, the timetable taped inside the glass ({{LINK}}) curling at its corners as it had for thirty years. Mrs Penhallow would be inside with the kettle and the wireless and the big ledger that nobody but Mrs Penhallow was allowed to touch, writing down the weather as if the weather might later be asked to account for itself. Marit liked her for it. In Garrow the sea took what it wanted and gave back what it felt like, and somebody ought to be keeping the books.",
                "\"You'll be wanting the lines singled,\" said a voice at her shoulder, and she did not have to turn to know it was Hollis.",
                "He had been skipper of the Kittiwake since before she was born, and he moved about the quay like a man who had paid for it. He was short and broad and very clean, with a white beard he trimmed every Sunday and a cap so old the badge had worn down to a shape like a thumbprint. He smelled of diesel and peppermints. When he was pleased he said nothing at all, and when he was displeased he said a great deal about something else.",
                "\"Singled and ready,\" Marit said. \"Engine's warm. Davey's below.\"",
                "\"Passengers?\"",
                "\"Four. The Lindqvist girl going back to college, the vet, and a couple from the mainland who asked me twice if it was safe.\"",
                "\"And what did you tell them?\"",
                "\"I told them it was the safest crossing on the coast, and that the skipper had never lost a soul.\"",
                "Hollis made a noise in his beard that might have been a laugh. \"Never lost one *yet*,\" he said, which was what he always said, and he went down the ladder to the wheelhouse with the stiff careful steps of a man whose knees had opinions.",
                "Marit stayed where she was a moment longer. Out past the breakwater the sea was the colour of slate and perfectly flat, the kind of calm that made the old men in the Anchor go quiet and look at their glasses. The forecast said nothing. The forecast, Mrs Penhallow liked to remark, was written by people in Exeter who had never been wet. Somewhere to the west, beyond the long dark shoulder of Garrow Head, the light on the point swung round and touched the cloud and went away again, patient as a clock.",
                "She went down to cast off.",
            ),
        ),
        Scene(
            "Manifest",
            listOf(
                "The Kittiwake carried what the island needed and very little that it wanted. Marit had the list on a clipboard under a sheet of plastic, written out in Mrs Penhallow's square capitals, and she checked it against the deck by torchlight while Davey brought the engine up from a mutter to a growl.",
                "- six crates of tinned goods for the shop at Polwenna\n- two drums of heating oil, lashed\n- the post, in three grey sacks\n- **a coffin**, empty, for old Mr Treloar, who was not yet dead but had asked\n- one bicycle, red, belonging to nobody anyone could name",
                "The coffin had come over on the afternoon boat from the mainland, pale new pine with brass handles, and Mr Treloar's daughter had telephoned twice to make sure it would be kept out of the rain. He wanted to see it, she said. He wanted to be sure of the fit. Marit had laughed at that, and then not laughed, because it was exactly the kind of thing her own grandfather would have done, and he had been dead nine years and she still missed him on nights like this.",
                "She read the last line twice. The bicycle was there, chained to the rail by the stern, its front wheel turned a little as if it had been ridden up the gangway and abandoned in a hurry. Its tyres were new. There was a bell on the handlebar, the old-fashioned kind with a lever, and when Marit touched it with one finger it gave a small bright ring that seemed much too loud for the night.",
                "\"Whose is that?\" she called up to the wheelhouse.",
                "Hollis leaned out of the window. In the green glow of the instruments his face looked carved. \"On the list, isn't it?\"",
                "\"It's on the list. It doesn't say whose.\"",
                "\"Then it's the island's,\" he said, as if that settled it, and pulled his head back in.",
                "Marit stood with the clipboard against her chest and looked at the bicycle for a long moment. On the island there were perhaps two hundred people, and she knew every one of them by their boots. None of them rode a red bicycle. None of them would have left one unlocked on a ferry, either, in December, with the post sacks and the coffin, as if it were simply one more thing that had to be got across.",
                "The passengers had settled in the saloon. Through the salt-smeared glass she could see the vet asleep already with his chin on his chest, and the Lindqvist girl reading, and the mainland couple sitting very upright side by side with their coats still buttoned, holding hands under the table where they thought no one could see. Marit felt the familiar small tenderness she always felt for passengers, who did not know the boat, and trusted it anyway.",
                "The ropes came aboard wet and heavy. The quay slid back. Garrow drew its lights together behind them like a woman gathering her skirts, and then the breakwater went past, close enough to touch, and they were out.",
            ),
        ),
        Scene(
            "Below decks",
            listOf(
                "Davey had the engine room the way other men had a garden. Everything in it was painted, labelled, wiped down or wrapped, and on the bulkhead above the workbench, in a frame he had made himself, hung a page torn from the old log of the Kittiwake. Marit had read it a hundred times. She read it again now, ducking under the pipes with a mug of tea for him in each hand.",
                "> 14th January. Wind NW force 3, sea slight, visibility good. Left Garrow 22.00 with 3 passengers and mails. Off Garrow Point at 22.40 observed a light on the water to the south-west where no vessel was. Stood towards it for ten minutes. Nothing found. Resumed course. Arrived Polwenna 23.55. All well.",
                "The handwriting was not Hollis's. It belonged to the skipper before him, a man called Penhallow, who had been Mrs Penhallow's husband and who had taken the Kittiwake out one night eleven years later and brought her back without him. They had found his cap. That was all. Mrs Penhallow had framed nothing and kept everything, and it had been Davey, quietly, who had asked for this one page.",
                "\"Tea,\" Marit said.",
                "\"You're a saint.\" Davey took the mug without looking away from the gauges. He was young, younger than her, with oil to the elbows and a face that blushed at nothing. \"Skipper all right?\"",
                "\"Skipper's Hollis.\"",
                "\"That's what I mean.\" He drank, and winced, and drank again. \"He was up the Anchor last night. Talking.\"",
                "\"Hollis doesn't talk.\"",
                "\"He does when he's had four. He was talking about the light.\" Davey nodded at the frame without turning his head. \"Said he'd seen it twice himself. Said it comes on nights like this. Flat calm, no wind, the tide on the turn.\" He gave her a sideways look. \"Slack water, he called it. When the sea can't make up its mind.\"",
                "Marit felt something cold settle at the base of her neck, the way it did sometimes on deck when a wave broke wrong. She told herself it was the draught from the ventilator.",
                "\"He was having you on.\"",
                "\"Maybe.\" Davey wiped his hands on a rag that was dirtier than they were. \"He's never had me on before, though. Not once in four years. Doesn't know how.\"",
                "Marit had come to the island at nineteen with a rucksack and a summer job and had never quite managed to leave. The work had got into her hands. She could splice a line in the dark now, and read the weather off the colour of the gulls, and tell from the sound of the engine through the soles of her boots when Davey was in a mood. She had stopped thinking of the mainland as home somewhere in her third winter, without noticing, the way you stop noticing a clock until it stops.",
                "Above them the hull boomed softly as the swell from the headland found it, a long slow sound like a door closing somewhere far off in a large house. The engine answered it with a shiver and went on. Marit stood in the warm oily light with her tea going cold and listened to the boat, and the boat told her nothing at all, which was what boats did when they were working well and also, she had learned, when they were keeping something back.",
            ),
        ),
        Scene(
            "Garrow Light",
            listOf(
                "By twenty to eleven they were off the point. Marit went up to the wheelhouse because it was where she went at twenty to eleven, every night, to stand at Hollis's shoulder while he brought the Kittiwake round the long reef that lay under the water off Garrow Head like a sleeping animal. You did not need two people for it. Hollis could have done it blind. But it had become a thing they did, the way some couples walk the dog together without needing to.",
                "The light swung over them. For a second the wheelhouse was full of white, every scratch on the glass lit up, every hair of Hollis's beard, and then it was gone and the dark rushed back in thicker than before.",
                "\"There,\" Hollis said.",
                "He did not point. He did not need to. To the south-west, low on the water, where there was no buoy and no boat and nothing at all but a mile of black sea, a light was burning. It was small and steady and faintly yellow, the colour of a lamp in a window, and it did not move with the swell the way a boat's light moves. It simply hung there, a hand's breadth above the water, as if the sea were a table and someone had set a candle down on it and gone away.",
                "Marit found that she had stopped breathing. She made herself start again.",
                "\"What is it?\"",
                "\"I don't know.\" Hollis's voice was quite calm. His hands on the wheel were quite still. \"I've seen it twice. Once with him, the first winter I crewed for him. Once on my own, the year after he went.\" He was silent for a moment. \"He stood towards it, the first time. You've read the log. Ten minutes, and nothing. The second time he stood towards it, I wasn't there.\"",
                "The light burned. The Kittiwake went on round the reef with her engine steady and her wake spreading silver behind her, and the light did not come nearer and did not go further away. Marit had the strange, sure feeling that it was watching them, the way a cat on a wall watches a car go by. Not with interest. With patience.",
                "Long afterwards she tried to describe it to herself and could not. It was not frightening, exactly. It was too quiet for that. It was more like walking into a room and knowing, before you could have said how, that someone had only just left it, that the chair was still warm, that the air still held the shape of a voice.",
                "\"We could call it in,\" she said. \"The coastguard, or--\"",
                "\"And tell them what? That there's a light on the sea?\" Hollis shook his head. \"They'll send the helicopter from Culdrose{{FOOTNOTE}}, and it'll find nothing, and Mrs Penhallow will hear of it by breakfast.\" He glanced at her for the first time. \"She's heard enough.\"",
                "In the saloon below, someone laughed. It was the Lindqvist girl, laughing at something in her book, and the sound came up through the deck small and clear and ordinary. Marit looked down at the bright windows and thought of the mainland couple holding hands under the table, and the vet asleep, and the post and the oil and the empty coffin and the red bicycle, all of it trusting the boat, all of it being carried.",
                "When she looked up again the light was gone.",
            ),
        ),
        Scene(
            "Slack water",
            listOf(
                "They came into Polwenna at five to midnight, on the top of the tide, and the harbour was so still that the Kittiwake's lights lay on the water in long unbroken columns, as if the boat were standing on stilts. Marit threw the bow line to the boy on the quay and he caught it and made it fast without a word. Nobody on the island said much after eleven. It was understood.",
                "The passengers went first. The vet woke and stretched and said it had been a lovely crossing, which it had. The mainland couple came down the gangway still holding hands, and the woman turned at the bottom and said, \"Thank you,\" to Marit with such feeling that Marit wondered, for a moment, what she had seen through the saloon glass. Then the Lindqvist girl, with her rucksack and her book. She stopped by the stern rail, and looked at the red bicycle, and looked at Marit.",
                "\"Is that for me?\" she said.",
                "Marit opened her mouth and found she had no answer. She looked at the clipboard. *One bicycle, red.* Nothing more.",
                "\"It's on the list,\" she said at last. \"It doesn't say whose.\"",
                "The girl considered this with great seriousness. She was perhaps nineteen, with her grandmother's sharp chin and her grandfather's habit of tilting her head when she was thinking. Then she smiled. \"Then it's the island's,\" she said, and unchained it, and wheeled it down the gangway, and rang the bell once at the bottom, small and bright, before she rode away up the hill into the dark.",
                "Marit stood for a long time with the clipboard in her hands.",
                "Up the hill a single window was lit in the Treloar house. Marit watched it for a while and thought of the old man sitting up in bed, waiting for his coffin the way other people wait for a parcel, impatient and pleased with himself, sure of the fit.",
                "Afterwards, when the post was ashore and the oil and the crates and the coffin, which the boy and Davey carried up the slip between them with a kind of embarrassed tenderness, Hollis came down from the wheelhouse and stood beside her at the rail. The tide was on the turn. You could see it if you knew how to look: the weed along the harbour wall hanging perfectly straight for a moment, neither rising nor falling, the whole sea holding its breath.",
                "\"Slack water,\" Hollis said.",
                "\"Davey told me.\"",
                "\"Davey talks too much.\" He took a peppermint from his pocket, looked at it, and put it back. \"He was a good man, Penhallow. He wasn't a fool. He saw something on the water and he went to see what it was, because that's what you do, out here. You go and see.\" He was quiet for a while. \"I've never gone. Twice now. I've never gone.\"",
                "Marit thought about that. She thought about the log in its frame, and the cap they had found, and the light hanging on the dark sea like a lamp in the window of a house that wasn't there. She thought about all the things the Kittiwake carried every night, and how many of them got where they were going.",
                "\"You brought us in,\" she said. \"All of us. That's what you do, out here, too.\"",
                "Hollis said nothing at all, which meant he was pleased. Then the tide turned, and the weed along the wall began very slowly to lean towards the sea, and they went aboard to make ready for the crossing home.",
            ),
        ),
    )

    /** The words as typed (before the editor's curly quotes), for a rough count. */
    val roughWords: Int get() = scenes.sumOf { s -> s.paragraphs.sumOf { p -> p.split(Regex("\\s+")).count { it.any(Char::isLetterOrDigit) } } } + FOOTNOTE.split(' ').size
}
