package com.nuvio.app.nawflix

data class SagaFilm(val id: String, val name: String, val year: String) {
    val poster: String get() = "https://images.metahub.space/poster/medium/$id/img"
}

data class SagaOrder(val label: String, val films: List<SagaFilm>)

data class Saga(val name: String, val orders: List<SagaOrder>)

/** The well known sagas and universes. Films are recognised by their IMDb identifier. */
object Sagas {
    private const val RELEASE = "Ordre de sortie"
    private const val STORY = "Ordre de l'histoire"

    /** [story] gives the places of the films in the other order, when the story does not follow the releases. */
    private fun saga(name: String, films: List<SagaFilm>, story: List<Int>? = null, release: String = RELEASE, told: String = STORY) = Saga(
        name,
        if (story == null) listOf(SagaOrder("Dans l'ordre", films))
        else listOf(SagaOrder(release, films), SagaOrder(told, story.map { films[it - 1] })),
    )

    /** [name] is the original one: the French one is used where there is one. */
    private fun film(id: String, name: String, year: String) = SagaFilm(id, FrenchTitles[id] ?: name, year)

    // One function each: all of them in one would be too long for the machine.
    private fun s0() = saga(
        "Marvel (MCU)",
        listOf(
            film("tt0371746", "Iron Man", "2008"),
            film("tt0800080", "The Incredible Hulk", "2008"),
            film("tt1228705", "Iron Man 2", "2010"),
            film("tt0800369", "Thor", "2011"),
            film("tt0458339", "Captain America: The First Avenger", "2011"),
            film("tt0848228", "The Avengers", "2012"),
            film("tt1300854", "Iron Man 3", "2013"),
            film("tt1981115", "Thor: The Dark World", "2013"),
            film("tt1843866", "Captain America: The Winter Soldier", "2014"),
            film("tt2015381", "Guardians of the Galaxy", "2014"),
            film("tt2395427", "Avengers: Age of Ultron", "2015"),
            film("tt0478970", "Ant-Man", "2015"),
            film("tt3498820", "Captain America: Civil War", "2016"),
            film("tt1211837", "Doctor Strange", "2016"),
            film("tt3896198", "Guardians of the Galaxy: Vol. 2", "2017"),
            film("tt2250912", "Spider-Man: Homecoming", "2017"),
            film("tt3501632", "Thor: Ragnarok", "2017"),
            film("tt1825683", "Black Panther", "2018"),
            film("tt4154756", "Avengers: Infinity War", "2018"),
            film("tt5095030", "Ant-Man and the Wasp", "2018"),
            film("tt4154664", "Captain Marvel", "2019"),
            film("tt4154796", "Avengers: Endgame", "2019"),
            film("tt6320628", "Spider-Man: Far from Home", "2019"),
            film("tt3480822", "Black Widow", "2021"),
            film("tt9376612", "Shang-Chi and the Legend of the Ten Rings", "2021"),
            film("tt9032400", "Eternals", "2021"),
            film("tt10872600", "Spider-Man: No Way Home", "2021"),
            film("tt9419884", "Doctor Strange in the Multiverse of Madness", "2022"),
            film("tt10648342", "Thor: Love and Thunder", "2022"),
            film("tt9114286", "Black Panther: Wakanda Forever", "2022"),
            film("tt10954600", "Ant-Man and the Wasp: Quantumania", "2023"),
            film("tt6791350", "Guardians of the Galaxy Vol. 3", "2023"),
            film("tt10676048", "The Marvels", "2023"),
            film("tt6263850", "Deadpool & Wolverine", "2024"),
            film("tt14513804", "Captain America: Brave New World", "2025"),
            film("tt20969586", "Thunderbolts*", "2025"),
            film("tt10676052", "The Fantastic Four: First Steps", "2025"),
            film("tt22084616", "Spider-Man: Brand New Day", "2026"),
            film("tt21357150", "Avengers: Doomsday", "2026"),
        ),
        listOf(5, 21, 1, 3, 2, 4, 6, 8, 7, 9, 10, 15, 11, 12, 13, 24, 18, 16, 14, 17, 20, 19, 22, 25, 23, 26, 27, 28, 30, 29, 31, 32, 33, 34, 35, 36, 37, 38, 39),
        "Ordre de sortie au cinéma",
        "Ordre chronologique du MCU",
    )

    private fun s1() = saga(
        "Star Wars",
        listOf(
            film("tt0076759", "Star Wars: Episode IV - A New Hope", "1977"),
            film("tt0080684", "Star Wars: Episode V - The Empire Strikes Back", "1980"),
            film("tt0086190", "Star Wars: Episode VI - Return of the Jedi", "1983"),
            film("tt0120915", "Star Wars: Episode I - The Phantom Menace", "1999"),
            film("tt0121765", "Star Wars: Episode II - Attack of the Clones", "2002"),
            film("tt0121766", "Star Wars: Episode III - Revenge of the Sith", "2005"),
            film("tt2488496", "Star Wars: Episode VII - The Force Awakens", "2015"),
            film("tt2527336", "Star Wars: Episode VIII - The Last Jedi", "2017"),
            film("tt2527338", "Star Wars: Episode IX - The Rise of Skywalker", "2019"),
        ),
        listOf(4, 5, 6, 1, 2, 3, 7, 8, 9),
        "Ordre de sortie (4, 5, 6 puis 1, 2, 3)",
        "Ordre de l'histoire (1, 2, 3, 4, 5, 6)",
    )

    private fun s2() = saga(
        "Le Seigneur des Anneaux",
        listOf(
            film("tt0120737", "The Lord of the Rings: The Fellowship of the Ring", "2001"),
            film("tt0167261", "The Lord of the Rings: The Two Towers", "2002"),
            film("tt0167260", "The Lord of the Rings: The Return of the King", "2003"),
            film("tt0903624", "The Hobbit: An Unexpected Journey", "2012"),
            film("tt1170358", "The Hobbit: The Desolation of Smaug", "2013"),
            film("tt2310332", "The Hobbit: The Battle of the Five Armies", "2014"),
        ),
        listOf(4, 5, 6, 1, 2, 3),
        "Ordre de sortie (l'Anneau puis le Hobbit)",
        "Ordre de l'histoire (le Hobbit d'abord)",
    )

    private fun s3() = saga(
        "Harry Potter",
        listOf(
            film("tt0241527", "Harry Potter and the Sorcerer's Stone", "2001"),
            film("tt0295297", "Harry Potter and the Chamber of Secrets", "2002"),
            film("tt0304141", "Harry Potter and the Prisoner of Azkaban", "2004"),
            film("tt0330373", "Harry Potter and the Goblet of Fire", "2005"),
            film("tt0373889", "Harry Potter and the Order of the Phoenix", "2007"),
            film("tt0417741", "Harry Potter and the Half-Blood Prince", "2009"),
            film("tt0926084", "Harry Potter and the Deathly Hallows: Part 1", "2010"),
            film("tt1201607", "Harry Potter and the Deathly Hallows: Part 2", "2011"),
        ),
    )

    private fun s4() = saga(
        "Les Animaux fantastiques",
        listOf(
            film("tt3183660", "Fantastic Beasts and Where to Find Them", "2016"),
            film("tt4123430", "Fantastic Beasts: The Crimes of Grindelwald", "2018"),
            film("tt4123432", "Fantastic Beasts: The Secrets of Dumbledore", "2022"),
        ),
    )

    private fun s5() = saga(
        "Hunger Games",
        listOf(
            film("tt1392170", "The Hunger Games", "2012"),
            film("tt1951264", "The Hunger Games: Catching Fire", "2013"),
            film("tt1951265", "The Hunger Games: Mockingjay - Part 1", "2014"),
            film("tt1951266", "The Hunger Games: Mockingjay - Part 2", "2015"),
            film("tt10545296", "The Hunger Games: The Ballad of Songbirds & Snakes", "2023"),
            film("tt32558705", "The Hunger Games: Sunrise on the Reaping", "2026"),
        ),
        listOf(5, 6, 1, 2, 3, 4),
    )

    private fun s6() = saga(
        "Matrix",
        listOf(
            film("tt0133093", "The Matrix", "1999"),
            film("tt0234215", "The Matrix Reloaded", "2003"),
            film("tt0242653", "The Matrix Revolutions", "2003"),
            film("tt10838180", "The Matrix Resurrections", "2021"),
        ),
    )

    private fun s7() = saga(
        "Pirates des Caraïbes",
        listOf(
            film("tt0325980", "Pirates of the Caribbean: The Curse of the Black Pearl", "2003"),
            film("tt0383574", "Pirates of the Caribbean: Dead Man's Chest", "2006"),
            film("tt0449088", "Pirates of the Caribbean: At World's End", "2007"),
            film("tt1298650", "Pirates of the Caribbean: On Stranger Tides", "2011"),
            film("tt1790809", "Pirates of the Caribbean: Dead Men Tell No Tales", "2017"),
        ),
    )

    private fun s8() = saga(
        "Indiana Jones",
        listOf(
            film("tt0082971", "Raiders of the Lost Ark", "1981"),
            film("tt0087469", "Indiana Jones and the Temple of Doom", "1984"),
            film("tt0097576", "Indiana Jones and the Last Crusade", "1989"),
            film("tt0367882", "Indiana Jones and the Kingdom of the Crystal Skull", "2008"),
            film("tt1462764", "Indiana Jones and the Dial of Destiny", "2023"),
        ),
        listOf(2, 1, 3, 4, 5),
    )

    private fun s9() = saga(
        "Retour vers le futur",
        listOf(
            film("tt0088763", "Back to the Future", "1985"),
            film("tt0096874", "Back to the Future Part II", "1989"),
            film("tt0099088", "Back to the Future Part III", "1990"),
        ),
    )

    private fun s10() = saga(
        "Jurassic Park",
        listOf(
            film("tt0107290", "Jurassic Park", "1993"),
            film("tt0119567", "The Lost World: Jurassic Park", "1997"),
            film("tt0163025", "Jurassic Park III", "2001"),
            film("tt0369610", "Jurassic World", "2015"),
            film("tt4881806", "Jurassic World: Fallen Kingdom", "2018"),
            film("tt8041270", "Jurassic World: Dominion", "2022"),
            film("tt31036941", "Jurassic World: Rebirth", "2025"),
        ),
    )

    private fun s11() = saga(
        "Le Parrain",
        listOf(
            film("tt0068646", "The Godfather", "1972"),
            film("tt0071562", "The Godfather Part II", "1974"),
            film("tt0099674", "The Godfather Part III", "1990"),
        ),
    )

    private fun s12() = saga(
        "Toy Story",
        listOf(
            film("tt0114709", "Toy Story", "1995"),
            film("tt0120363", "Toy Story 2", "1999"),
            film("tt0435761", "Toy Story 3", "2010"),
            film("tt1979376", "Toy Story 4", "2019"),
            film("tt29355505", "Toy Story 5", "2026"),
        ),
    )

    private fun s13() = saga(
        "Shrek",
        listOf(
            film("tt0126029", "Shrek", "2001"),
            film("tt0298148", "Shrek 2", "2004"),
            film("tt0413267", "Shrek the Third", "2007"),
            film("tt0892791", "Shrek Forever After", "2010"),
        ),
    )

    private fun s14() = saga(
        "Fast and Furious",
        listOf(
            film("tt0232500", "The Fast and the Furious", "2001"),
            film("tt0322259", "2 Fast 2 Furious", "2003"),
            film("tt0463985", "The Fast and the Furious: Tokyo Drift", "2006"),
            film("tt1013752", "Fast & Furious", "2009"),
            film("tt1596343", "Fast Five", "2011"),
            film("tt1905041", "Fast & Furious 6", "2013"),
            film("tt2820852", "Furious 7", "2015"),
            film("tt4630562", "The Fate of the Furious", "2017"),
            film("tt5433138", "F9: The Fast Saga", "2021"),
            film("tt5433140", "Fast X", "2023"),
        ),
        listOf(1, 2, 4, 5, 6, 3, 7, 8, 9, 10),
    )

    private fun s15() = saga(
        "Mission Impossible",
        listOf(
            film("tt0117060", "Mission: Impossible", "1996"),
            film("tt0120755", "Mission: Impossible II", "2000"),
            film("tt0317919", "Mission: Impossible III", "2006"),
            film("tt1229238", "Mission: Impossible - Ghost Protocol", "2011"),
            film("tt2381249", "Mission: Impossible - Rogue Nation", "2015"),
            film("tt4912910", "Mission: Impossible - Fallout", "2018"),
            film("tt9603212", "Mission: Impossible - Dead Reckoning Part One", "2023"),
            film("tt9603208", "Mission: Impossible - The Final Reckoning", "2025"),
        ),
    )

    private fun s16() = saga(
        "John Wick",
        listOf(
            film("tt2911666", "John Wick", "2014"),
            film("tt4425200", "John Wick: Chapter 2", "2017"),
            film("tt6146586", "John Wick: Chapter 3 - Parabellum", "2019"),
            film("tt10366206", "John Wick: Chapter 4", "2023"),
        ),
    )

    private fun s17() = saga(
        "Alien",
        listOf(
            film("tt0078748", "Alien", "1979"),
            film("tt0090605", "Aliens", "1986"),
            film("tt0103644", "Alien³", "1992"),
            film("tt0118583", "Alien: Resurrection", "1997"),
            film("tt1446714", "Prometheus", "2012"),
            film("tt2316204", "Alien: Covenant", "2017"),
            film("tt18412256", "Alien: Romulus", "2024"),
        ),
        listOf(5, 6, 1, 7, 2, 3, 4),
    )

    private fun s18() = saga(
        "Terminator",
        listOf(
            film("tt0088247", "The Terminator", "1984"),
            film("tt0103064", "Terminator 2: Judgment Day", "1991"),
            film("tt0181852", "Terminator 3: Rise of the Machines", "2003"),
            film("tt0438488", "Terminator Salvation", "2009"),
            film("tt1340138", "Terminator Genisys", "2015"),
            film("tt6450804", "Terminator: Dark Fate", "2019"),
        ),
    )

    private fun s19() = saga(
        "Twilight",
        listOf(
            film("tt1099212", "Twilight", "2008"),
            film("tt1259571", "The Twilight Saga: New Moon", "2009"),
            film("tt1325004", "The Twilight Saga: Eclipse", "2010"),
            film("tt1324999", "The Twilight Saga: Breaking Dawn - Part 1", "2011"),
            film("tt1673434", "The Twilight Saga: Breaking Dawn - Part 2", "2012"),
        ),
    )

    private fun s20() = saga(
        "The Dark Knight",
        listOf(
            film("tt0372784", "Batman Begins", "2005"),
            film("tt0468569", "The Dark Knight", "2008"),
            film("tt1345836", "The Dark Knight Rises", "2012"),
        ),
    )

    private fun s21() = saga(
        "Spider-Man",
        listOf(
            film("tt0145487", "Spider-Man", "2002"),
            film("tt0316654", "Spider-Man 2", "2004"),
            film("tt0413300", "Spider-Man 3", "2007"),
        ),
    )

    private fun s22() = saga(
        "Le Labyrinthe",
        listOf(
            film("tt1790864", "The Maze Runner", "2014"),
            film("tt4046784", "Maze Runner: The Scorch Trials", "2015"),
            film("tt4500922", "Maze Runner: The Death Cure", "2018"),
        ),
    )

    private fun s23() = saga(
        "Dune",
        listOf(
            film("tt1160419", "Dune", "2021"),
            film("tt15239678", "Dune: Part Two", "2024"),
            film("tt31378509", "Dune: Part Three", "2026"),
        ),
    )

    private fun s24() = saga(
        "Avatar",
        listOf(
            film("tt0499549", "Avatar", "2009"),
            film("tt1630029", "Avatar: The Way of Water", "2022"),
            film("tt1757678", "Avatar: Fire and Ash", "2025"),
        ),
    )

    private fun s25() = saga(
        "X-Men",
        listOf(
            film("tt0120903", "X-Men", "2000"),
            film("tt0290334", "X2", "2003"),
            film("tt0376994", "X-Men: The Last Stand", "2006"),
            film("tt0458525", "X-Men Origins: Wolverine", "2009"),
            film("tt1270798", "X-Men: First Class", "2011"),
            film("tt1430132", "The Wolverine", "2013"),
            film("tt1877832", "X-Men: Days of Future Past", "2014"),
            film("tt1431045", "Deadpool", "2016"),
            film("tt3385516", "X-Men: Apocalypse", "2016"),
            film("tt3315342", "Logan", "2017"),
            film("tt5463162", "Deadpool 2", "2018"),
            film("tt6565702", "X-Men: Dark Phoenix", "2019"),
            film("tt4682266", "The New Mutants", "2020"),
        ),
        listOf(5, 7, 4, 9, 12, 1, 2, 3, 6, 8, 11, 13, 10),
    )

    private fun s26() = saga(
        "DC (DCEU)",
        listOf(
            film("tt0770828", "Man of Steel", "2013"),
            film("tt2975590", "Batman v Superman: Dawn of Justice", "2016"),
            film("tt1386697", "Suicide Squad", "2016"),
            film("tt0451279", "Wonder Woman", "2017"),
            film("tt0974015", "Justice League", "2017"),
            film("tt1477834", "Aquaman", "2018"),
            film("tt0448115", "Shazam!", "2019"),
            film("tt7713068", "Birds of Prey", "2020"),
            film("tt7126948", "Wonder Woman 1984", "2020"),
            film("tt6334354", "The Suicide Squad", "2021"),
            film("tt6443346", "Black Adam", "2022"),
            film("tt10151854", "Shazam! Fury of the Gods", "2023"),
            film("tt0439572", "The Flash", "2023"),
            film("tt9362930", "Blue Beetle", "2023"),
            film("tt9663764", "Aquaman and the Lost Kingdom", "2023"),
        ),
        listOf(4, 9, 1, 2, 3, 5, 6, 7, 8, 10, 11, 12, 13, 14, 15),
    )

    private fun s27() = saga(
        "The Amazing Spider-Man",
        listOf(
            film("tt0948470", "The Amazing Spider-Man", "2012"),
            film("tt1872181", "The Amazing Spider-Man 2", "2014"),
        ),
    )

    private fun s28() = saga(
        "Spider-Verse",
        listOf(
            film("tt4633694", "Spider-Man: Into the Spider-Verse", "2018"),
            film("tt9362722", "Spider-Man: Across the Spider-Verse", "2023"),
        ),
    )

    private fun s29() = saga(
        "Venom",
        listOf(
            film("tt1270797", "Venom", "2018"),
            film("tt7097896", "Venom: Let There Be Carnage", "2021"),
            film("tt16366836", "Venom: The Last Dance", "2024"),
        ),
    )

    private fun s30() = saga(
        "Les Quatre Fantastiques",
        listOf(
            film("tt0120667", "Fantastic Four", "2005"),
            film("tt0486576", "Fantastic Four: Rise of the Silver Surfer", "2007"),
        ),
    )

    private fun s31() = saga(
        "Blade",
        listOf(
            film("tt0120611", "Blade", "1998"),
            film("tt0187738", "Blade II", "2002"),
            film("tt0359013", "Blade: Trinity", "2004"),
        ),
    )

    private fun s32() = saga(
        "Batman (1989-1997)",
        listOf(
            film("tt0096895", "Batman", "1989"),
            film("tt0103776", "Batman Returns", "1992"),
            film("tt0112462", "Batman Forever", "1995"),
            film("tt0118688", "Batman & Robin", "1997"),
        ),
    )

    private fun s33() = saga(
        "Superman",
        listOf(
            film("tt0078346", "Superman", "1978"),
            film("tt0081573", "Superman II", "1980"),
            film("tt0086393", "Superman III", "1983"),
            film("tt0094074", "Superman IV: The Quest for Peace", "1987"),
        ),
    )

    private fun s34() = saga(
        "James Bond",
        listOf(
            film("tt0055928", "Dr. No", "1962"),
            film("tt0057076", "From Russia with Love", "1963"),
            film("tt0058150", "Goldfinger", "1964"),
            film("tt0059800", "Thunderball", "1965"),
            film("tt0062512", "You Only Live Twice", "1967"),
            film("tt0064757", "On Her Majesty's Secret Service", "1969"),
            film("tt0066995", "Diamonds Are Forever", "1971"),
            film("tt0070328", "Live and Let Die", "1973"),
            film("tt0071807", "The Man with the Golden Gun", "1974"),
            film("tt0076752", "The Spy Who Loved Me", "1977"),
            film("tt0079574", "Moonraker", "1979"),
            film("tt0082398", "For Your Eyes Only", "1981"),
            film("tt0086034", "Octopussy", "1983"),
            film("tt0090264", "A View to a Kill", "1985"),
            film("tt0093428", "The Living Daylights", "1987"),
            film("tt0097742", "Licence to Kill", "1989"),
            film("tt0113189", "GoldenEye", "1995"),
            film("tt0120347", "Tomorrow Never Dies", "1997"),
            film("tt0143145", "The World Is Not Enough", "1999"),
            film("tt0246460", "Die Another Day", "2002"),
            film("tt0381061", "Casino Royale", "2006"),
            film("tt0830515", "Quantum of Solace", "2008"),
            film("tt1074638", "Skyfall", "2012"),
            film("tt2379713", "Spectre", "2015"),
            film("tt2382320", "No Time to Die", "2021"),
        ),
    )

    private fun s35() = saga(
        "Moi, moche et méchant",
        listOf(
            film("tt1323594", "Despicable Me", "2010"),
            film("tt1690953", "Despicable Me 2", "2013"),
            film("tt2293640", "Minions", "2015"),
            film("tt3469046", "Despicable Me 3", "2017"),
            film("tt5113044", "Minions: The Rise of Gru", "2022"),
            film("tt7510222", "Despicable Me 4", "2024"),
        ),
        listOf(3, 5, 1, 2, 4, 6),
    )

    private fun s36() = saga(
        "L'Âge de glace",
        listOf(
            film("tt0268380", "Ice Age", "2002"),
            film("tt0438097", "Ice Age: The Meltdown", "2006"),
            film("tt1080016", "Ice Age: Dawn of the Dinosaurs", "2009"),
            film("tt1667889", "Ice Age: Continental Drift", "2012"),
            film("tt3416828", "Ice Age: Collision Course", "2016"),
        ),
    )

    private fun s37() = saga(
        "Kung Fu Panda",
        listOf(
            film("tt0441773", "Kung Fu Panda", "2008"),
            film("tt1302011", "Kung Fu Panda 2", "2011"),
            film("tt2267968", "Kung Fu Panda 3", "2016"),
            film("tt21692408", "Kung Fu Panda 4", "2024"),
        ),
    )

    private fun s38() = saga(
        "Dragons",
        listOf(
            film("tt0892769", "How to Train Your Dragon", "2010"),
            film("tt1646971", "How to Train Your Dragon 2", "2014"),
            film("tt2386490", "How to Train Your Dragon: The Hidden World", "2019"),
        ),
    )

    private fun s39() = saga(
        "Madagascar",
        listOf(
            film("tt0351283", "Madagascar", "2005"),
            film("tt0479952", "Madagascar: Escape 2 Africa", "2008"),
            film("tt1277953", "Madagascar 3: Europe's Most Wanted", "2012"),
            film("tt1911658", "Penguins of Madagascar", "2014"),
        ),
    )

    private fun s40() = saga(
        "Cars",
        listOf(
            film("tt0317219", "Cars", "2006"),
            film("tt1216475", "Cars 2", "2011"),
            film("tt3606752", "Cars 3", "2017"),
        ),
    )

    private fun s41() = saga(
        "Les Indestructibles",
        listOf(
            film("tt0317705", "The Incredibles", "2004"),
            film("tt3606756", "Incredibles 2", "2018"),
        ),
    )

    private fun s42() = saga(
        "Monstres & Cie",
        listOf(
            film("tt0198781", "Monsters, Inc.", "2001"),
            film("tt1453405", "Monsters University", "2013"),
        ),
        listOf(2, 1),
    )

    private fun s43() = saga(
        "Nemo et Dory",
        listOf(
            film("tt0266543", "Finding Nemo", "2003"),
            film("tt2277860", "Finding Dory", "2016"),
        ),
    )

    private fun s44() = saga(
        "Vice-versa",
        listOf(
            film("tt2096673", "Inside Out", "2015"),
            film("tt22022452", "Inside Out 2", "2024"),
        ),
    )

    private fun s45() = saga(
        "La Reine des neiges",
        listOf(
            film("tt2294629", "Frozen", "2013"),
            film("tt4520988", "Frozen II", "2019"),
        ),
    )

    private fun s46() = saga(
        "Vaiana",
        listOf(
            film("tt3521164", "Moana", "2016"),
            film("tt13622970", "Moana 2", "2024"),
        ),
    )

    private fun s47() = saga(
        "Zootopie",
        listOf(
            film("tt2948356", "Zootopia", "2016"),
            film("tt26443597", "Zootopia 2", "2025"),
        ),
    )

    private fun s48() = saga(
        "Les Mondes de Ralph",
        listOf(
            film("tt1772341", "Wreck-It Ralph", "2012"),
            film("tt5848272", "Ralph Breaks the Internet", "2018"),
        ),
    )

    private fun s49() = saga(
        "Hôtel Transylvanie",
        listOf(
            film("tt0837562", "Hotel Transylvania", "2012"),
            film("tt2510894", "Hotel Transylvania 2", "2015"),
            film("tt5220122", "Hotel Transylvania 3: Summer Vacation", "2018"),
            film("tt9848626", "Hotel Transylvania 4: Transformania", "2022"),
        ),
    )

    private fun s50() = saga(
        "Sonic",
        listOf(
            film("tt3794354", "Sonic the Hedgehog", "2020"),
            film("tt12412888", "Sonic the Hedgehog 2", "2022"),
            film("tt18259086", "Sonic the Hedgehog 3", "2024"),
        ),
    )

    private fun s51() = saga(
        "La Planète des singes",
        listOf(
            film("tt1318514", "Rise of the Planet of the Apes", "2011"),
            film("tt2103281", "Dawn of the Planet of the Apes", "2014"),
            film("tt3450958", "War for the Planet of the Apes", "2017"),
            film("tt11389872", "Kingdom of the Planet of the Apes", "2024"),
        ),
    )

    private fun s52() = saga(
        "Rocky et Creed",
        listOf(
            film("tt0075148", "Rocky", "1976"),
            film("tt0079817", "Rocky II", "1979"),
            film("tt0084602", "Rocky III", "1982"),
            film("tt0089927", "Rocky IV", "1985"),
            film("tt0100507", "Rocky V", "1990"),
            film("tt0479143", "Rocky Balboa", "2006"),
            film("tt3076658", "Creed", "2015"),
            film("tt6343314", "Creed II", "2018"),
            film("tt11145118", "Creed III", "2023"),
        ),
    )

    private fun s53() = saga(
        "Rambo",
        listOf(
            film("tt0083944", "First Blood", "1982"),
            film("tt0089880", "Rambo: First Blood Part II", "1985"),
            film("tt0095956", "Rambo III", "1988"),
            film("tt0462499", "Rambo", "2008"),
            film("tt1206885", "Rambo: Last Blood", "2019"),
        ),
    )

    private fun s54() = saga(
        "Die Hard",
        listOf(
            film("tt0095016", "Die Hard", "1988"),
            film("tt0099423", "Die Hard 2", "1990"),
            film("tt0112864", "Die Hard with a Vengeance", "1995"),
            film("tt0337978", "Live Free or Die Hard", "2007"),
            film("tt1606378", "A Good Day to Die Hard", "2013"),
        ),
    )

    private fun s55() = saga(
        "L'Arme fatale",
        listOf(
            film("tt0093409", "Lethal Weapon", "1987"),
            film("tt0097733", "Lethal Weapon 2", "1989"),
            film("tt0104714", "Lethal Weapon 3", "1992"),
            film("tt0122151", "Lethal Weapon 4", "1998"),
        ),
    )

    private fun s56() = saga(
        "Mad Max",
        listOf(
            film("tt0079501", "Mad Max", "1979"),
            film("tt0082694", "Mad Max 2", "1981"),
            film("tt0089530", "Mad Max: Beyond Thunderdome", "1985"),
            film("tt1392190", "Mad Max: Fury Road", "2015"),
            film("tt12037194", "Furiosa: A Mad Max Saga", "2024"),
        ),
        listOf(1, 2, 3, 5, 4),
    )

    private fun s57() = saga(
        "Jason Bourne",
        listOf(
            film("tt0258463", "The Bourne Identity", "2002"),
            film("tt0372183", "The Bourne Supremacy", "2004"),
            film("tt0440963", "The Bourne Ultimatum", "2007"),
            film("tt1194173", "The Bourne Legacy", "2012"),
            film("tt4196776", "Jason Bourne", "2016"),
        ),
    )

    private fun s58() = saga(
        "Men in Black",
        listOf(
            film("tt0119654", "Men in Black", "1997"),
            film("tt0120912", "Men in Black II", "2002"),
            film("tt1409024", "Men in Black 3", "2012"),
            film("tt2283336", "Men in Black: International", "2019"),
        ),
    )

    private fun s59() = saga(
        "Ocean's",
        listOf(
            film("tt0240772", "Ocean's Eleven", "2001"),
            film("tt0349903", "Ocean's Twelve", "2004"),
            film("tt0496806", "Ocean's Thirteen", "2007"),
            film("tt5164214", "Ocean's Eight", "2018"),
        ),
    )

    private fun s60() = saga(
        "Predator",
        listOf(
            film("tt0093773", "Predator", "1987"),
            film("tt0100403", "Predator 2", "1990"),
            film("tt1424381", "Predators", "2010"),
            film("tt3829266", "The Predator", "2018"),
            film("tt11866324", "Prey", "2022"),
            film("tt31227572", "Predator: Badlands", "2025"),
        ),
        listOf(5, 1, 2, 3, 4, 6),
    )

    private fun s61() = saga(
        "Transformers",
        listOf(
            film("tt0418279", "Transformers", "2007"),
            film("tt1055369", "Transformers: Revenge of the Fallen", "2009"),
            film("tt1399103", "Transformers: Dark of the Moon", "2011"),
            film("tt2109248", "Transformers: Age of Extinction", "2014"),
            film("tt3371366", "Transformers: The Last Knight", "2017"),
            film("tt4701182", "Bumblebee", "2018"),
            film("tt5090568", "Transformers: Rise of the Beasts", "2023"),
        ),
        listOf(6, 7, 1, 2, 3, 4, 5),
    )

    private fun s62() = saga(
        "Conjuring",
        listOf(
            film("tt1457767", "The Conjuring", "2013"),
            film("tt3322940", "Annabelle", "2014"),
            film("tt3065204", "The Conjuring 2", "2016"),
            film("tt5140878", "Annabelle: Creation", "2017"),
            film("tt5814060", "The Nun", "2018"),
            film("tt8350360", "Annabelle Comes Home", "2019"),
            film("tt7069210", "The Conjuring: The Devil Made Me Do It", "2021"),
            film("tt10160976", "The Nun II", "2023"),
            film("tt22898462", "The Conjuring: Last Rites", "2025"),
        ),
        listOf(5, 4, 8, 2, 1, 6, 3, 7, 9),
    )

    private fun s63() = saga(
        "Saw",
        listOf(
            film("tt0387564", "Saw", "2004"),
            film("tt0432348", "Saw II", "2005"),
            film("tt0489270", "Saw III", "2006"),
            film("tt0890870", "Saw IV", "2007"),
            film("tt1132626", "Saw V", "2008"),
            film("tt1233227", "Saw VI", "2009"),
            film("tt1477076", "Saw 3D", "2010"),
            film("tt3348730", "Jigsaw", "2017"),
            film("tt10342730", "Spiral", "2021"),
            film("tt21807222", "Saw X", "2023"),
        ),
        listOf(1, 10, 2, 3, 4, 5, 6, 7, 8, 9),
    )

    private fun s64() = saga(
        "Scream",
        listOf(
            film("tt0117571", "Scream", "1996"),
            film("tt0120082", "Scream 2", "1997"),
            film("tt0134084", "Scream 3", "2000"),
            film("tt1262416", "Scream 4", "2011"),
            film("tt11245972", "Scream", "2022"),
            film("tt17663992", "Scream VI", "2023"),
            film("tt27047903", "Scream 7", "2026"),
        ),
    )

    private fun s65() = saga(
        "Insidious",
        listOf(
            film("tt1591095", "Insidious", "2010"),
            film("tt2226417", "Insidious: Chapter 2", "2013"),
            film("tt3195644", "Insidious: Chapter 3", "2015"),
            film("tt5726086", "Insidious: The Last Key", "2018"),
            film("tt13405778", "Insidious: The Red Door", "2023"),
        ),
        listOf(3, 4, 1, 2, 5),
    )

    private fun s66() = saga(
        "Destination finale",
        listOf(
            film("tt0195714", "Final Destination", "2000"),
            film("tt0309593", "Final Destination 2", "2003"),
            film("tt0414982", "Final Destination 3", "2006"),
            film("tt1144884", "The Final Destination", "2009"),
            film("tt1622979", "Final Destination 5", "2011"),
            film("tt9619824", "Final Destination: Bloodlines", "2025"),
        ),
    )

    private fun s67() = saga(
        "Resident Evil",
        listOf(
            film("tt0120804", "Resident Evil", "2002"),
            film("tt0318627", "Resident Evil: Apocalypse", "2004"),
            film("tt0432021", "Resident Evil: Extinction", "2007"),
            film("tt1220634", "Resident Evil: Afterlife", "2010"),
            film("tt1855325", "Resident Evil: Retribution", "2012"),
            film("tt2592614", "Resident Evil: The Final Chapter", "2016"),
        ),
    )

    private fun s68() = saga(
        "American Nightmare (The Purge)",
        listOf(
            film("tt2184339", "The Purge", "2013"),
            film("tt2975578", "The Purge: Anarchy", "2014"),
            film("tt4094724", "The Purge: Election Year", "2016"),
            film("tt6133466", "The First Purge", "2018"),
            film("tt10327252", "The Forever Purge", "2021"),
        ),
        listOf(4, 1, 2, 3, 5),
    )

    private fun s69() = saga(
        "Sans un bruit",
        listOf(
            film("tt6644200", "A Quiet Place", "2018"),
            film("tt8332922", "A Quiet Place Part II", "2020"),
            film("tt13433802", "A Quiet Place: Day One", "2024"),
        ),
        listOf(3, 1, 2),
    )

    private fun s70() = saga(
        "Ça",
        listOf(
            film("tt1396484", "It", "2017"),
            film("tt7349950", "It: Chapter Two", "2019"),
        ),
    )

    private fun s71() = saga(
        "Kingsman",
        listOf(
            film("tt2802144", "Kingsman: The Secret Service", "2014"),
            film("tt4649466", "Kingsman: The Golden Circle", "2017"),
            film("tt6856242", "The King's Man", "2021"),
        ),
        listOf(3, 1, 2),
    )

    private fun s72() = saga(
        "Insaisissables",
        listOf(
            film("tt1670345", "Now You See Me", "2013"),
            film("tt3110958", "Now You See Me 2", "2016"),
            film("tt4712810", "Now You See Me: Now You Don't", "2025"),
        ),
    )

    private fun s73() = saga(
        "Equalizer",
        listOf(
            film("tt0455944", "The Equalizer", "2014"),
            film("tt3766354", "The Equalizer 2", "2018"),
            film("tt17024450", "The Equalizer 3", "2023"),
        ),
    )

    private fun s74() = saga(
        "Taken",
        listOf(
            film("tt0936501", "Taken", "2008"),
            film("tt1397280", "Taken 2", "2012"),
            film("tt2446042", "Taken 3", "2014"),
        ),
    )

    private fun s75() = saga(
        "Expendables",
        listOf(
            film("tt1320253", "The Expendables", "2010"),
            film("tt1764651", "The Expendables 2", "2012"),
            film("tt2333784", "The Expendables 3", "2014"),
            film("tt3291150", "The Expendables 4", "2023"),
        ),
    )

    private fun s76() = saga(
        "Very Bad Trip",
        listOf(
            film("tt1119646", "The Hangover", "2009"),
            film("tt1411697", "The Hangover Part II", "2011"),
            film("tt1951261", "The Hangover Part III", "2013"),
        ),
    )

    private fun s77() = saga(
        "American Pie",
        listOf(
            film("tt0163651", "American Pie", "1999"),
            film("tt0252866", "American Pie 2", "2001"),
            film("tt0328828", "American Wedding", "2003"),
            film("tt1605630", "American Reunion", "2012"),
        ),
    )

    private fun s78() = saga(
        "Maman, j'ai raté l'avion",
        listOf(
            film("tt0099785", "Home Alone", "1990"),
            film("tt0104431", "Home Alone 2: Lost in New York", "1992"),
        ),
    )

    private fun s79() = saga(
        "Narnia",
        listOf(
            film("tt0363771", "The Chronicles of Narnia: The Lion, the Witch and the Wardrobe", "2005"),
            film("tt0499448", "The Chronicles of Narnia: Prince Caspian", "2008"),
            film("tt0980970", "The Chronicles of Narnia: The Voyage of the Dawn Treader", "2010"),
        ),
    )

    private fun s80() = saga(
        "Percy Jackson",
        listOf(
            film("tt0814255", "Percy Jackson & the Olympians: The Lightning Thief", "2010"),
            film("tt1854564", "Percy Jackson: Sea of Monsters", "2013"),
        ),
    )

    private fun s81() = saga(
        "Divergente",
        listOf(
            film("tt1840309", "Divergent", "2014"),
            film("tt2908446", "Insurgent", "2015"),
            film("tt3410834", "Allegiant", "2016"),
        ),
    )

    private fun s82() = saga(
        "La Nuit au musée",
        listOf(
            film("tt0477347", "Night at the Museum", "2006"),
            film("tt1078912", "Night at the Museum: Battle of the Smithsonian", "2009"),
            film("tt2692250", "Night at the Museum: Secret of the Tomb", "2014"),
        ),
    )

    private fun s83() = saga(
        "SOS Fantômes",
        listOf(
            film("tt0087332", "Ghostbusters", "1984"),
            film("tt0097428", "Ghostbusters II", "1989"),
            film("tt4513678", "Ghostbusters: Afterlife", "2021"),
            film("tt21235248", "Ghostbusters: Frozen Empire", "2024"),
        ),
    )

    private fun s84() = saga(
        "MonsterVerse",
        listOf(
            film("tt0831387", "Godzilla", "2014"),
            film("tt3731562", "Kong: Skull Island", "2017"),
            film("tt3741700", "Godzilla: King of the Monsters", "2019"),
            film("tt5034838", "Godzilla vs. Kong", "2021"),
            film("tt14539740", "Godzilla X Kong: The New Empire", "2024"),
        ),
        listOf(2, 1, 3, 4, 5),
    )

    private fun s85() = saga(
        "Gladiator",
        listOf(
            film("tt0172495", "Gladiator", "2000"),
            film("tt9218128", "Gladiator II", "2024"),
        ),
    )

    private fun s86() = saga(
        "Top Gun",
        listOf(
            film("tt0092099", "Top Gun", "1986"),
            film("tt1745960", "Top Gun: Maverick", "2022"),
        ),
    )

    private fun s87() = saga(
        "À couteaux tirés",
        listOf(
            film("tt8946378", "Knives Out", "2019"),
            film("tt11564570", "Glass Onion", "2022"),
            film("tt14364480", "Wake Up Dead Man", "2025"),
        ),
    )

    private fun s88() = saga(
        "Sherlock Holmes",
        listOf(
            film("tt0988045", "Sherlock Holmes", "2009"),
            film("tt1515091", "Sherlock Holmes: A Game of Shadows", "2011"),
        ),
    )

    private fun s89() = saga(
        "Jumanji",
        listOf(
            film("tt0113497", "Jumanji", "1995"),
            film("tt2283362", "Jumanji: Welcome to the Jungle", "2017"),
            film("tt7975244", "Jumanji: The Next Level", "2019"),
        ),
    )

    private fun s90() = saga(
        "Le Transporteur",
        listOf(
            film("tt0293662", "The Transporter", "2002"),
            film("tt0388482", "Transporter 2", "2005"),
            film("tt1129442", "Transporter 3", "2008"),
        ),
    )

    private fun s91() = saga(
        "Rush Hour",
        listOf(
            film("tt0120812", "Rush Hour", "1998"),
            film("tt0266915", "Rush Hour 2", "2001"),
            film("tt0293564", "Rush Hour 3", "2007"),
        ),
    )

    private fun s92() = saga(
        "Bad Boys",
        listOf(
            film("tt0112442", "Bad Boys", "1995"),
            film("tt0172156", "Bad Boys II", "2003"),
            film("tt1502397", "Bad Boys for Life", "2020"),
            film("tt4919268", "Bad Boys: Ride or Die", "2024"),
        ),
    )

    private fun s93() = saga(
        "La Momie",
        listOf(
            film("tt0120616", "The Mummy", "1999"),
            film("tt0209163", "The Mummy Returns", "2001"),
            film("tt0859163", "The Mummy: Tomb of the Dragon Emperor", "2008"),
        ),
    )

    private fun s94() = saga(
        "Tron",
        listOf(
            film("tt0084827", "Tron", "1982"),
            film("tt1104001", "Tron: Legacy", "2010"),
            film("tt6604188", "Tron: Ares", "2025"),
        ),
    )

    private fun s95() = saga(
        "Blade Runner",
        listOf(
            film("tt0083658", "Blade Runner", "1982"),
            film("tt1856101", "Blade Runner 2049", "2017"),
        ),
    )

    private fun s96() = saga(
        "28 jours plus tard",
        listOf(
            film("tt0289043", "28 Days Later", "2002"),
            film("tt0463854", "28 Weeks Later", "2007"),
            film("tt10548174", "28 Years Later", "2025"),
        ),
    )

    private fun s97() = saga(
        "Paddington",
        listOf(
            film("tt1109624", "Paddington", "2014"),
            film("tt4468740", "Paddington 2", "2017"),
            film("tt5822536", "Paddington in Peru", "2024"),
        ),
    )

    private fun s98() = saga(
        "Le Chat potté",
        listOf(
            film("tt0448694", "Puss in Boots", "2011"),
            film("tt3915174", "Puss in Boots: The Last Wish", "2022"),
        ),
    )

    private fun s99() = saga(
        "Astérix (films)",
        listOf(
            film("tt0133385", "Astérix et Obélix contre César", "1999"),
            film("tt0250223", "Asterix & Obelix: Mission Cleopatra", "2002"),
            film("tt0463872", "Asterix at the Olympic Games", "2008"),
            film("tt1597522", "Astérix and Obélix: God Save Britannia", "2012"),
            film("tt11210390", "Asterix & Obelix: The Middle Kingdom", "2023"),
        ),
    )

    private fun s100() = saga(
        "Taxi",
        listOf(
            film("tt0152930", "Taxi", "1998"),
            film("tt0183869", "Taxi 2", "2000"),
            film("tt0295721", "Taxi 3", "2003"),
            film("tt0804540", "Taxi 4", "2007"),
            film("tt7238392", "Taxi 5", "2018"),
        ),
    )

    private fun s101() = saga(
        "Les Visiteurs",
        listOf(
            film("tt0108500", "The Visitors", "1993"),
            film("tt0120882", "The Visitors II: The Corridors of Time", "1998"),
            film("tt2441982", "The Visitors: Bastille Day", "2016"),
        ),
    )

    private fun s102() = saga(
        "OSS 117",
        listOf(
            film("tt0464913", "OSS 117: Cairo, Nest of Spies", "2006"),
            film("tt1167660", "OSS 117: Lost in Rio", "2009"),
            film("tt7972012", "OSS 117: From Africa with Love", "2021"),
        ),
    )

    private fun s103() = saga(
        "Les Tuche",
        listOf(
            film("tt1793931", "Les Tuche", "2011"),
            film("tt4926538", "Les Tuche 2", "2016"),
            film("tt7066382", "Les Tuche 3", "2018"),
            film("tt12847352", "Les Tuche 4", "2021"),
            film("tt33613785", "God Save the Tuche", "2025"),
        ),
    )

    val all: List<Saga> by lazy {
        listOf(
            s0(),
            s1(),
            s2(),
            s3(),
            s4(),
            s5(),
            s6(),
            s7(),
            s8(),
            s9(),
            s10(),
            s11(),
            s12(),
            s13(),
            s14(),
            s15(),
            s16(),
            s17(),
            s18(),
            s19(),
            s20(),
            s21(),
            s22(),
            s23(),
            s24(),
            s25(),
            s26(),
            s27(),
            s28(),
            s29(),
            s30(),
            s31(),
            s32(),
            s33(),
            s34(),
            s35(),
            s36(),
            s37(),
            s38(),
            s39(),
            s40(),
            s41(),
            s42(),
            s43(),
            s44(),
            s45(),
            s46(),
            s47(),
            s48(),
            s49(),
            s50(),
            s51(),
            s52(),
            s53(),
            s54(),
            s55(),
            s56(),
            s57(),
            s58(),
            s59(),
            s60(),
            s61(),
            s62(),
            s63(),
            s64(),
            s65(),
            s66(),
            s67(),
            s68(),
            s69(),
            s70(),
            s71(),
            s72(),
            s73(),
            s74(),
            s75(),
            s76(),
            s77(),
            s78(),
            s79(),
            s80(),
            s81(),
            s82(),
            s83(),
            s84(),
            s85(),
            s86(),
            s87(),
            s88(),
            s89(),
            s90(),
            s91(),
            s92(),
            s93(),
            s94(),
            s95(),
            s96(),
            s97(),
            s98(),
            s99(),
            s100(),
            s101(),
            s102(),
            s103(),
        )
    }

    private val byFilm by lazy { all.flatMap { saga -> saga.orders.first().films.map { it.id to saga } }.toMap() }

    fun of(id: String?): Saga? = byFilm[id]
}
