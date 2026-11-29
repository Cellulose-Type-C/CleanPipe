package org.cleanpipe.home

import androidx.compose.runtime.Immutable

/** One area or topic of the Homeplays taxonomy, with the phrases it searches for. */
@Immutable
data class HomeplaysTopic(
    val id: String,
    val label: String,
    val queries: List<String>,
    /** The narrower topics of an area; empty for a leaf. */
    val topics: List<HomeplaysTopic> = emptyList()
)

/** A broad interest of the first survey step. */
@Immutable
data class HomeplaysBroad(
    val id: String,
    val label: String,
    val queries: List<String>,
    val areas: List<HomeplaysTopic>
)

private fun topic(id: String, label: String, vararg queries: String) =
    HomeplaysTopic(id, label, queries.toList())

private fun area(
    id: String,
    label: String,
    topics: List<HomeplaysTopic>,
    vararg queries: String
) = HomeplaysTopic(id, label, queries.toList(), topics)

private fun broad(
    id: String,
    label: String,
    areas: List<HomeplaysTopic>,
    vararg queries: String
) = HomeplaysBroad(id, label, queries.toList(), areas)

/**
 * The starter taxonomy: broad interests, the areas inside them, and a few everyday topics under
 * each. The lists are deliberately wide enough for hobby and entertainment viewing, not only
 * formal subjects. IDs are stable and must not change when labels do.
 */
object HomeplaysTopics {
    val broad: List<HomeplaysBroad> = listOf(
        broad(
            "animals-pets", "Animals & pets",
            listOf(
                area(
                    "cats", "Cats",
                    listOf(
                        topic("funny-cats", "Funny cats", "funny cats", "cat videos"),
                        topic("cat-care", "Cat care", "cat care tips", "kitten care"),
                        topic("cat-rescues", "Cat rescues", "cat rescue videos", "kitten rescue")
                    ),
                    "funny cats", "cat videos", "cats"
                ),
                area(
                    "dogs", "Dogs",
                    listOf(
                        topic("funny-dogs", "Funny dogs", "funny dogs", "dog videos"),
                        topic("dog-training", "Dog training", "dog training videos", "puppy training"),
                        topic("dog-rescues", "Dog rescues", "dog rescue videos", "street dog rescue"),
                        topic("dog-breeds", "Breeds", "dog breeds", "puppy breeds")
                    ),
                    "dog videos", "funny dogs", "dogs"
                ),
                area(
                    "birds", "Birds",
                    listOf(
                        topic("pet-birds", "Pet birds", "pet birds", "parrot videos"),
                        topic("bird-sounds", "Bird sounds", "bird sounds", "bird singing"),
                        topic("bird-care", "Bird care", "bird care tips", "pet bird care")
                    ),
                    "birds", "pet bird videos"
                ),
                area(
                    "aquarium-fish", "Aquarium & fish",
                    listOf(
                        topic("aquarium-setup", "Aquarium setup", "aquarium setup", "planted aquarium"),
                        topic("aquarium-fish", "Fish", "aquarium fish", "tropical fish"),
                        topic("aquascaping", "Aquascaping", "aquascaping", "aquarium aquascape")
                    ),
                    "aquarium", "aquarium fish", "fish tank"
                ),
                area(
                    "wildlife", "Wildlife",
                    listOf(
                        topic("wildlife-documentary", "Wildlife documentaries", "wildlife documentary", "nature documentary"),
                        topic("backyard-wildlife", "Backyard wildlife", "backyard wildlife", "garden wildlife"),
                        topic("animal-rescues", "Animal rescues", "animal rescue videos", "wildlife rescue")
                    ),
                    "wildlife", "wild animal videos", "nature wildlife"
                ),
                area(
                    "farm-animals", "Farm animals",
                    listOf(
                        topic("farm-life", "Farm life", "farm animals", "farm life vlog"),
                        topic("homestead-animals", "Homestead animals", "homestead animals", "backyard chickens"),
                        topic("animal-care", "Animal care", "farm animal care", "livestock care")
                    ),
                    "farm animals", "homestead animals"
                )
            ),
            "funny animal videos", "animal rescue videos", "pet videos"
        ),
        broad(
            "art-making", "Art & making",
            listOf(
                area(
                    "drawing", "Drawing & painting",
                    listOf(
                        topic("drawing-tutorials", "Drawing tutorials", "drawing tutorial", "how to draw"),
                        topic("sketchbook", "Sketchbook tours", "sketchbook tour", "sketching"),
                        topic("digital-art", "Digital art", "digital art tutorial", "procreate tutorial")
                    ),
                    "drawing tutorials", "drawing videos", "painting videos"
                ),
                area(
                    "crafts", "Crafts",
                    listOf(
                        topic("diy-crafts", "DIY crafts", "diy crafts", "craft ideas"),
                        topic("paper-crafts", "Paper crafts", "paper crafts", "paper art"),
                        topic("resin-art", "Resin art", "resin art", "resin crafts")
                    ),
                    "diy crafts", "craft videos", "handmade crafts"
                ),
                area(
                    "sewing", "Sewing",
                    listOf(
                        topic("sewing-tutorials", "Sewing tutorials", "sewing tutorial", "beginners sewing"),
                        topic("sewing-projects", "Sewing projects", "sewing projects", "diy sewing"),
                        topic("quilting", "Quilting", "quilting", "patchwork quilt")
                    ),
                    "sewing", "sewing tutorials"
                ),
                area(
                    "woodworking", "Woodworking",
                    listOf(
                        topic("woodworking-projects", "Projects", "woodworking projects", "diy woodworking"),
                        topic("wood-turning", "Wood turning", "wood turning", "lathe projects"),
                        topic("furniture-building", "Furniture", "furniture building", "diy furniture")
                    ),
                    "woodworking", "woodworking projects", "woodworking tutorial"
                ),
                area(
                    "3d-printing", "3D printing",
                    listOf(
                        topic("3d-printing-projects", "Projects", "3d printing projects", "3d printed"),
                        topic("3d-printing-tips", "Tips", "3d printing tips", "3d printer setup"),
                        topic("3d-modeling", "3D modeling", "3d modeling tutorial", "blender tutorial")
                    ),
                    "3d printing", "3d printing projects"
                ),
                area(
                    "photography", "Photography",
                    listOf(
                        topic("photography-tips", "Tips", "photography tips", "photography tutorial"),
                        topic("camera-gear", "Camera gear", "camera gear", "camera review"),
                        topic("photo-editing", "Editing", "photo editing", "lightroom tutorial")
                    ),
                    "photography", "photography tips", "camera videos"
                )
            ),
            "art tutorials", "diy crafts", "creative projects"
        ),
        broad(
            "autos-transport", "Autos & transport",
            listOf(
                area(
                    "dashcam", "Dashcam footage",
                    listOf(
                        topic("road-incidents", "Road incidents", "dashcam road incidents", "dashcam accidents"),
                        topic("close-calls", "Close calls", "dashcam close calls", "dashcam near miss"),
                        topic("scenic-drives", "Scenic drives", "scenic driving dashcam", "scenic drive")
                    ),
                    "dashcam footage", "dashcam videos", "dashcam compilation"
                ),
                area(
                    "cars", "Cars",
                    listOf(
                        topic("car-reviews", "Reviews", "car reviews", "car review"),
                        topic("car-repairs", "Repairs", "car repair", "diy car repair"),
                        topic("classic-cars", "Classic cars", "classic cars", "vintage cars")
                    ),
                    "car videos", "car reviews", "cars"
                ),
                area(
                    "motorcycles", "Motorcycles",
                    listOf(
                        topic("motorcycle-rides", "Rides", "motorcycle ride", "motorcycle pov"),
                        topic("motorcycle-repairs", "Repairs", "motorcycle repair", "motorcycle maintenance"),
                        topic("motovlogs", "Motovlogs", "motovlog", "motorcycle vlog")
                    ),
                    "motorcycles", "motorcycle videos"
                ),
                area(
                    "trucks", "Trucks",
                    listOf(
                        topic("trucking-life", "Trucking life", "trucking life", "truck driver vlog"),
                        topic("truck-repairs", "Trucks & repairs", "truck repair", "semi truck"),
                        topic("heavy-trucks", "Heavy trucks", "heavy trucks", "truck videos")
                    ),
                    "trucks", "trucking videos"
                ),
                area(
                    "trains", "Trains",
                    listOf(
                        topic("train-spotting", "Train spotting", "train spotting", "train videos"),
                        topic("train-cab-rides", "Cab rides", "train cab ride", "train driver view"),
                        topic("model-trains", "Model trains", "model trains", "model railway")
                    ),
                    "trains", "train videos"
                ),
                area(
                    "aviation", "Aviation",
                    listOf(
                        topic("aviation-videos", "Aviation", "aviation videos", "airplanes"),
                        topic("plane-spotting", "Plane spotting", "plane spotting", "airport videos"),
                        topic("flight-training", "Flight training", "flight training", "pilot training")
                    ),
                    "aviation", "airplane videos"
                ),
                area(
                    "ships", "Ships & boats",
                    listOf(
                        topic("ships", "Ships", "ship videos", "cargo ship"),
                        topic("boats", "Boats", "boat videos", "sailing"),
                        topic("maritime", "Maritime", "maritime videos", "life at sea")
                    ),
                    "ships", "boat videos"
                ),
                area(
                    "road-trips", "Road trips",
                    listOf(
                        topic("road-trip-vlogs", "Road trip vlogs", "road trip vlog", "road trip"),
                        topic("scenic-roads", "Scenic roads", "scenic road trip", "best driving roads"),
                        topic("travel-by-car", "Travel by car", "car travel", "driving holiday")
                    ),
                    "road trips", "road trip videos"
                )
            ),
            "dashcam footage", "car videos", "transport videos"
        ),
        broad(
            "comedy", "Comedy",
            listOf(
                area(
                    "sketches", "Sketches",
                    listOf(
                        topic("comedy-sketches", "Comedy sketches", "comedy sketch", "funny sketch"),
                        topic("stand-up", "Stand-up", "stand up comedy", "standup comedy"),
                        topic("parody", "Parody", "parody videos", "funny parody")
                    ),
                    "comedy sketches", "funny sketches", "comedy videos"
                ),
                area(
                    "memes-clips", "Memes & clips",
                    listOf(
                        topic("meme-compilations", "Memes", "meme compilation", "memes"),
                        topic("funny-clips", "Funny clips", "funny clips", "funny shorts"),
                        topic("viral-videos", "Viral videos", "viral videos", "internet videos")
                    ),
                    "funny videos", "meme videos", "funny clips"
                ),
                area(
                    "bloopers", "Bloopers",
                    listOf(
                        topic("bloopers", "Bloopers", "bloopers", "blooper reel"),
                        topic("fails", "Fails", "funny fails", "fails compilation"),
                        topic("outtakes", "Outtakes", "outtakes", "behind the scenes funny")
                    ),
                    "bloopers", "funny fails"
                )
            ),
            "comedy videos", "funny videos", "comedy sketches"
        ),
        broad(
            "education", "Education",
            listOf(
                area(
                    "history", "History",
                    listOf(
                        topic("history-documentaries", "Documentaries", "history documentary", "history videos"),
                        topic("ancient-history", "Ancient history", "ancient history", "ancient civilizations"),
                        topic("history-explained", "Explained", "history explained", "history facts")
                    ),
                    "history", "history documentary", "history explained"
                ),
                area(
                    "science-education", "Science",
                    listOf(
                        topic("science-experiments", "Experiments", "science experiments", "science experiments at home"),
                        topic("science-explained", "Explained", "science explained", "how science works"),
                        topic("space-education", "Space", "space documentary", "astronomy explained")
                    ),
                    "science videos", "science explained", "science experiments"
                ),
                area(
                    "languages", "Language learning",
                    listOf(
                        topic("language-learning", "Learning", "language learning", "learn a language"),
                        topic("english-lessons", "English lessons", "english lessons", "learn english"),
                        topic("polyglot", "Polyglot", "polyglot videos", "language tips")
                    ),
                    "language learning", "language lessons"
                ),
                area(
                    "explainers", "Explainers",
                    listOf(
                        topic("educational-videos", "Educational videos", "educational videos", "learn something new"),
                        topic("how-things-work", "How things work", "how things work", "how it works"),
                        topic("curiosity", "Curiosity", "interesting facts", "curious videos")
                    ),
                    "explained", "educational videos", "how things work"
                ),
                area(
                    "documentaries", "Documentaries",
                    listOf(
                        topic("documentaries", "Documentaries", "documentary", "documentaries"),
                        topic("nature-documentaries", "Nature", "nature documentary", "wildlife documentary"),
                        topic("historical-documentaries", "History", "history documentary", "ancient history documentary")
                    ),
                    "documentaries", "documentary videos"
                )
            ),
            "educational videos", "explained", "documentaries"
        ),
        broad(
            "food", "Food",
            listOf(
                area(
                    "recipes", "Recipes",
                    listOf(
                        topic("quick-recipes", "Quick recipes", "quick recipes", "easy recipes"),
                        topic("dinner-recipes", "Dinner", "dinner recipes", "dinner ideas"),
                        topic("meal-prep", "Meal prep", "meal prep", "meal prep ideas")
                    ),
                    "recipes", "easy recipes", "cooking videos"
                ),
                area(
                    "baking", "Baking",
                    listOf(
                        topic("bread-baking", "Bread", "bread baking", "how to make bread"),
                        topic("cake-decorating", "Cakes", "cake decorating", "cake recipes"),
                        topic("pastries", "Pastries", "pastry recipes", "pastries")
                    ),
                    "baking", "baking recipes", "baking videos"
                ),
                area(
                    "street-food", "Street food",
                    listOf(
                        topic("street-food-tours", "Street food tours", "street food tour", "street food videos"),
                        topic("food-markets", "Food markets", "food market", "market food"),
                        topic("local-food", "Local food", "local food", "traditional food")
                    ),
                    "street food", "street food videos"
                ),
                area(
                    "restaurant-reviews", "Restaurant reviews",
                    listOf(
                        topic("food-reviews", "Food reviews", "food review", "food review videos"),
                        topic("restaurant-tours", "Restaurant tours", "restaurant tour", "restaurant review"),
                        topic("best-places", "Best places to eat", "best places to eat", "where to eat")
                    ),
                    "food reviews", "restaurant reviews"
                ),
                area(
                    "food-science", "Food science",
                    listOf(
                        topic("cooking-science", "Cooking science", "cooking science", "food science"),
                        topic("food-facts", "Food facts", "food facts", "food myths"),
                        topic("kitchen-experiments", "Kitchen experiments", "kitchen experiments", "cooking experiments")
                    ),
                    "food science", "cooking science"
                )
            ),
            "recipes", "cooking videos", "food videos"
        ),
        broad(
            "gaming", "Gaming",
            listOf(
                area(
                    "gameplay", "Gameplay",
                    listOf(
                        topic("gameplay-videos", "Gameplay", "gameplay", "gameplay videos"),
                        topic("walkthroughs", "Walkthroughs", "walkthrough", "game walkthrough"),
                        topic("live-streams", "Live streams", "live gaming", "gaming stream")
                    ),
                    "gaming videos", "gameplay", "video games"
                ),
                area(
                    "game-reviews", "Reviews & news",
                    listOf(
                        topic("game-reviews", "Reviews", "game reviews", "game review"),
                        topic("gaming-news", "News", "gaming news", "video game news"),
                        topic("retro-games", "Retro games", "retro games", "retro gaming")
                    ),
                    "game reviews", "gaming news"
                ),
                area(
                    "guides", "Guides",
                    listOf(
                        topic("gaming-tips", "Tips", "gaming tips", "game tips"),
                        topic("speedruns", "Speedruns", "speedruns", "speedrun"),
                        topic("build-guides", "Builds", "game build guide", "best build")
                    ),
                    "gaming guides", "game tips"
                ),
                area(
                    "esports", "Esports",
                    listOf(
                        topic("esports", "Esports", "esports", "esports videos"),
                        topic("tournament-highlights", "Highlights", "esports highlights", "tournament highlights"),
                        topic("competitive-gaming", "Competitive", "competitive gaming", "pro gameplay")
                    ),
                    "esports", "esports highlights"
                )
            ),
            "gaming videos", "gameplay", "video games"
        ),
        broad(
            "home-garden", "Home & garden",
            listOf(
                area(
                    "gardening", "Gardening",
                    listOf(
                        topic("gardening-tips", "Tips", "gardening tips", "gardening for beginners"),
                        topic("vegetable-garden", "Vegetables", "vegetable garden", "grow vegetables"),
                        topic("houseplants", "Houseplants", "houseplants", "indoor plants")
                    ),
                    "gardening", "gardening videos", "plant videos"
                ),
                area(
                    "diy-home", "DIY home",
                    listOf(
                        topic("home-improvement", "Improvement", "home improvement", "home renovation"),
                        topic("diy-projects", "Projects", "diy home projects", "home diy"),
                        topic("renovation", "Renovation", "home renovation", "house renovation")
                    ),
                    "home improvement", "diy home", "home projects"
                ),
                area(
                    "cleaning", "Cleaning & organization",
                    listOf(
                        topic("cleaning-tips", "Cleaning", "cleaning tips", "home cleaning"),
                        topic("organization", "Organization", "home organization", "organizing ideas"),
                        topic("decluttering", "Decluttering", "decluttering", "minimalist home")
                    ),
                    "cleaning tips", "home organization"
                ),
                area(
                    "home-tours", "Home tours",
                    listOf(
                        topic("home-tours", "Home tours", "home tour", "house tour"),
                        topic("tiny-houses", "Tiny houses", "tiny house", "tiny home tour"),
                        topic("interior-design", "Interior design", "interior design", "home decor")
                    ),
                    "home tours", "interior design"
                )
            ),
            "home improvement", "gardening", "diy home"
        ),
        broad(
            "lifestyle", "Lifestyle",
            listOf(
                area(
                    "vlogs", "Vlogs",
                    listOf(
                        topic("daily-vlogs", "Daily vlogs", "daily vlog", "day in the life"),
                        topic("lifestyle-vlogs", "Lifestyle", "lifestyle vlog", "lifestyle videos"),
                        topic("weekend-vlogs", "Weekends", "weekend vlog", "weekend videos")
                    ),
                    "lifestyle videos", "vlogs", "day in the life"
                ),
                area(
                    "fashion", "Fashion",
                    listOf(
                        topic("fashion-tips", "Tips", "fashion tips", "style tips"),
                        topic("outfit-ideas", "Outfits", "outfit ideas", "outfit inspiration"),
                        topic("thrift-flips", "Thrift flips", "thrift flip", "thrifted outfits")
                    ),
                    "fashion", "outfit ideas"
                ),
                area(
                    "wellness", "Wellness",
                    listOf(
                        topic("self-care", "Self care", "self care", "self care routine"),
                        topic("minimalism", "Minimalism", "minimalism", "minimalist lifestyle"),
                        topic("mindfulness", "Mindfulness", "mindfulness", "calm videos")
                    ),
                    "self care", "wellness videos"
                ),
                area(
                    "productivity", "Productivity",
                    listOf(
                        topic("productivity-tips", "Productivity", "productivity tips", "productivity"),
                        topic("study-tips", "Study tips", "study tips", "how to study"),
                        topic("organization", "Organization", "life organization", "planning routine")
                    ),
                    "productivity", "self improvement"
                )
            ),
            "lifestyle videos", "vlogs", "self improvement"
        ),
        broad(
            "movies-tv", "Movies & TV",
            listOf(
                area(
                    "movie-reviews", "Movies",
                    listOf(
                        topic("movie-reviews", "Reviews", "movie review", "movie reviews"),
                        topic("film-analysis", "Analysis", "film analysis", "movie analysis"),
                        topic("trailers", "Trailers", "movie trailers", "new trailers")
                    ),
                    "movie reviews", "movie videos", "film videos"
                ),
                area(
                    "tv-shows", "TV shows",
                    listOf(
                        topic("tv-show-reviews", "Reviews", "tv show review", "series review"),
                        topic("series-recaps", "Recaps", "tv series recap", "show recap"),
                        topic("best-tv-shows", "Recommendations", "best tv shows", "tv show recommendations")
                    ),
                    "tv show videos", "tv series"
                ),
                area(
                    "animation", "Animation",
                    listOf(
                        topic("animated-shorts", "Animated shorts", "animated shorts", "animation videos"),
                        topic("anime", "Anime", "anime", "anime videos"),
                        topic("animation-bts", "Behind the scenes", "animation behind the scenes", "animation process")
                    ),
                    "animation", "animated videos"
                ),
                area(
                    "filmmaking", "Filmmaking",
                    listOf(
                        topic("filmmaking-tips", "Tips", "filmmaking tips", "filmmaking tutorial"),
                        topic("short-films", "Short films", "short films", "short film"),
                        topic("cinematography", "Cinematography", "cinematography", "camera cinematography")
                    ),
                    "filmmaking", "short films"
                )
            ),
            "movie reviews", "film videos", "tv show clips"
        ),
        broad(
            "music", "Music",
            listOf(
                area(
                    "music-discovery", "Genres",
                    listOf(
                        topic("music-discovery", "Discover", "new music", "music discovery"),
                        topic("music-mixes", "Mixes", "music mix", "music playlist"),
                        topic("genres", "Genres", "music genres", "genre playlist")
                    ),
                    "music videos", "new music", "music playlist"
                ),
                area(
                    "live-performances", "Live",
                    listOf(
                        topic("live-performances", "Live performances", "live performance", "live music"),
                        topic("concert-videos", "Concerts", "concert videos", "live concert"),
                        topic("sessions", "Sessions", "live session", "music session")
                    ),
                    "live music", "live performance"
                ),
                area(
                    "covers", "Covers",
                    listOf(
                        topic("covers", "Covers", "covers", "cover songs"),
                        topic("acoustic-covers", "Acoustic", "acoustic covers", "acoustic songs"),
                        topic("mashups", "Mashups", "mashups", "music mashup")
                    ),
                    "covers", "cover songs"
                ),
                area(
                    "production", "Production",
                    listOf(
                        topic("music-production", "Production", "music production", "music production tutorial"),
                        topic("beat-making", "Beat making", "beat making", "how to make beats"),
                        topic("mixing-mastering", "Mixing", "mixing tutorial", "mastering music")
                    ),
                    "music production", "beat making"
                ),
                area(
                    "instruments", "Instruments",
                    listOf(
                        topic("guitar-lessons", "Guitar", "guitar lessons", "guitar tutorial"),
                        topic("piano-lessons", "Piano", "piano lessons", "piano tutorial"),
                        topic("drumming", "Drums", "drum lessons", "drumming")
                    ),
                    "instrument lessons", "music lessons"
                )
            ),
            "music videos", "live music", "new music"
        ),
        broad(
            "news-society", "News & society",
            listOf(
                area(
                    "news", "News",
                    listOf(
                        topic("news", "News", "news", "daily news"),
                        topic("world-news", "World news", "world news", "international news"),
                        topic("local-news", "Local news", "local news", "local stories")
                    ),
                    "news", "news videos", "daily news"
                ),
                area(
                    "explainers", "Explained",
                    listOf(
                        topic("news-explained", "News explained", "news explained", "news analysis"),
                        topic("current-events", "Current events", "current events", "world events"),
                        topic("documentary-news", "Documentaries", "news documentary", "investigative documentary")
                    ),
                    "news explained", "current events"
                ),
                area(
                    "society", "Society & culture",
                    listOf(
                        topic("social-issues", "Social issues", "social issues", "society videos"),
                        topic("culture", "Culture", "culture videos", "cultural stories"),
                        topic("interviews", "Interviews", "interviews", "interview videos")
                    ),
                    "society", "culture videos"
                )
            ),
            "news", "explained news", "interviews"
        ),
        broad(
            "outdoors-nature", "Outdoors & nature",
            listOf(
                area(
                    "camping", "Camping",
                    listOf(
                        topic("camping", "Camping", "camping", "camping videos"),
                        topic("bushcraft", "Bushcraft", "bushcraft", "survival skills"),
                        topic("camp-cooking", "Camp cooking", "camp cooking", "campfire cooking")
                    ),
                    "camping", "camping videos"
                ),
                area(
                    "hiking", "Hiking",
                    listOf(
                        topic("hiking", "Hiking", "hiking", "hiking videos"),
                        topic("hiking-trails", "Trails", "hiking trails", "trail guide"),
                        topic("hiking-gear", "Gear", "hiking gear", "hiking equipment")
                    ),
                    "hiking", "hiking trails"
                ),
                area(
                    "fishing", "Fishing",
                    listOf(
                        topic("fishing", "Fishing", "fishing", "fishing videos"),
                        topic("fly-fishing", "Fly fishing", "fly fishing", "fly tying"),
                        topic("fishing-tips", "Tips", "fishing tips", "fishing techniques")
                    ),
                    "fishing", "fishing videos"
                ),
                area(
                    "nature", "Nature",
                    listOf(
                        topic("nature-documentaries", "Documentaries", "nature documentary", "nature videos"),
                        topic("wildlife-nature", "Wildlife", "wildlife videos", "animals in nature"),
                        topic("landscapes", "Landscapes", "nature landscapes", "scenic nature")
                    ),
                    "nature videos", "nature documentary"
                ),
                area(
                    "weather", "Weather",
                    listOf(
                        topic("weather", "Weather", "weather", "weather videos"),
                        topic("storms", "Storms", "storm videos", "severe weather"),
                        topic("storm-chasing", "Storm chasing", "storm chasing", "tornado videos")
                    ),
                    "weather", "storms"
                )
            ),
            "outdoors", "nature videos", "camping"
        ),
        broad(
            "science", "Science",
            listOf(
                area(
                    "space", "Space",
                    listOf(
                        topic("space", "Space", "space", "space videos"),
                        topic("astronomy", "Astronomy", "astronomy", "astronomy explained"),
                        topic("rockets", "Rockets", "rocket launches", "rocket videos")
                    ),
                    "space", "astronomy", "rocket launches"
                ),
                area(
                    "physics", "Physics",
                    listOf(
                        topic("physics", "Physics", "physics", "physics videos"),
                        topic("physics-explained", "Explained", "physics explained", "how physics works"),
                        topic("experiments", "Experiments", "physics experiments", "science experiments")
                    ),
                    "physics", "physics explained"
                ),
                area(
                    "biology", "Biology",
                    listOf(
                        topic("biology", "Biology", "biology", "biology videos"),
                        topic("evolution", "Evolution", "evolution", "natural selection"),
                        topic("microscopy", "Microscopy", "microscopy", "microscope videos")
                    ),
                    "biology", "biology videos"
                ),
                area(
                    "engineering", "Engineering",
                    listOf(
                        topic("engineering", "Engineering", "engineering", "engineering videos"),
                        topic("how-it-works", "How it works", "how it works", "engineering explained"),
                        topic("build-projects", "Projects", "engineering projects", "diy engineering")
                    ),
                    "engineering", "engineering explained"
                )
            ),
            "science", "science explained", "science videos"
        ),
        broad(
            "sports", "Sports",
            listOf(
                area(
                    "football", "Football",
                    listOf(
                        topic("football", "Football", "football", "football videos"),
                        topic("football-highlights", "Highlights", "football highlights", "soccer highlights"),
                        topic("football-skills", "Skills", "football skills", "soccer skills")
                    ),
                    "football", "football highlights"
                ),
                area(
                    "basketball", "Basketball",
                    listOf(
                        topic("basketball", "Basketball", "basketball", "basketball videos"),
                        topic("basketball-highlights", "Highlights", "basketball highlights", "nba highlights"),
                        topic("basketball-drills", "Drills", "basketball drills", "basketball training")
                    ),
                    "basketball", "basketball highlights"
                ),
                area(
                    "fitness", "Fitness",
                    listOf(
                        topic("fitness", "Fitness", "fitness", "fitness videos"),
                        topic("workouts", "Workouts", "workout videos", "home workout"),
                        topic("running", "Running", "running", "running tips")
                    ),
                    "fitness", "workout videos"
                ),
                area(
                    "extreme", "Extreme sports",
                    listOf(
                        topic("extreme-sports", "Extreme", "extreme sports", "extreme sports videos"),
                        topic("skateboarding", "Skateboarding", "skateboarding", "skate videos"),
                        topic("climbing", "Climbing", "climbing", "rock climbing")
                    ),
                    "extreme sports", "skateboarding"
                ),
                area(
                    "highlights", "Highlights & analysis",
                    listOf(
                        topic("sports-highlights", "Highlights", "sports highlights", "best plays"),
                        topic("sports-analysis", "Analysis", "sports analysis", "match analysis"),
                        topic("sports-training", "Training", "sports training", "athlete training")
                    ),
                    "sports highlights", "sports analysis"
                )
            ),
            "sports highlights", "sports", "training"
        ),
        broad(
            "technology", "Technology",
            listOf(
                area(
                    "cybersecurity", "Cybersecurity",
                    listOf(
                        topic("network-security", "Network security", "network security tutorial", "network security explained"),
                        topic("ethical-hacking", "Ethical hacking", "ethical hacking", "ethical hacking tutorial"),
                        topic("security-tools", "Security tools", "security tools", "cybersecurity tools")
                    ),
                    "cybersecurity", "network security", "ethical hacking"
                ),
                area(
                    "networking", "Networking",
                    listOf(
                        topic("networking", "Networking", "networking", "networking tutorial"),
                        topic("home-network", "Home network", "home network", "home networking"),
                        topic("networking-basics", "Basics", "networking basics", "networking explained")
                    ),
                    "networking", "networking basics"
                ),
                area(
                    "programming", "Programming",
                    listOf(
                        topic("programming", "Programming", "programming", "programming tutorial"),
                        topic("coding-tutorials", "Coding tutorials", "coding tutorial", "learn to code"),
                        topic("software-development", "Software", "software development", "software engineering")
                    ),
                    "programming", "coding tutorials"
                ),
                area(
                    "phones-computers", "Phones & computers",
                    listOf(
                        topic("phones", "Phones", "phone reviews", "smartphone"),
                        topic("smartphone-reviews", "Reviews", "smartphone reviews", "phone review"),
                        topic("android", "Android", "android", "android tips")
                    ),
                    "phones", "smartphone reviews"
                ),
                area(
                    "ai", "AI",
                    listOf(
                        topic("artificial-intelligence", "AI", "artificial intelligence", "ai explained"),
                        topic("ai-tools", "AI tools", "ai tools", "ai tutorial"),
                        topic("machine-learning", "Machine learning", "machine learning", "machine learning tutorial")
                    ),
                    "ai", "artificial intelligence", "ai tools"
                ),
                area(
                    "hardware", "Hardware",
                    listOf(
                        topic("pc-building", "PC building", "pc building", "build a pc"),
                        topic("hardware-reviews", "Reviews", "hardware reviews", "pc hardware"),
                        topic("tech-news", "Tech news", "tech news", "technology news")
                    ),
                    "pc building", "hardware reviews"
                )
            ),
            "technology", "tech reviews", "tech explained"
        ),
        broad(
            "travel", "Travel",
            listOf(
                area(
                    "destinations", "Destinations",
                    listOf(
                        topic("travel-guides", "Guides", "travel guide", "travel guides"),
                        topic("city-tours", "City tours", "city tour", "city walking tour"),
                        topic("hidden-gems", "Hidden gems", "hidden gems", "travel destinations")
                    ),
                    "travel videos", "travel guide"
                ),
                area(
                    "road-trips-travel", "Road trips",
                    listOf(
                        topic("road-trips", "Road trips", "road trip", "road trip vlog"),
                        topic("van-life", "Van life", "van life", "van life tour"),
                        topic("scenic-drives", "Scenic drives", "scenic drive", "driving tour")
                    ),
                    "road trips", "van life"
                ),
                area(
                    "budget-travel", "Budget travel",
                    listOf(
                        topic("budget-travel", "Budget", "budget travel", "cheap travel"),
                        topic("backpacking", "Backpacking", "backpacking", "backpacking travel"),
                        topic("travel-tips", "Tips", "travel tips", "travel hacks")
                    ),
                    "budget travel", "travel tips"
                ),
                area(
                    "food-travel", "Food & travel",
                    listOf(
                        topic("street-food-travel", "Street food", "street food tour", "street food"),
                        topic("local-food", "Local food", "local food", "traditional food"),
                        topic("food-tours", "Food tours", "food tour", "food travel")
                    ),
                    "food travel", "street food tour"
                )
            ),
            "travel videos", "travel guide", "walking tours"
        ),
        HomeplaysBroad(
            id = "something-else",
            label = "Something else",
            queries = emptyList(),
            areas = emptyList()
        )
    )

    private val index: Map<String, HomeplaysBroad> = broad.associateBy { it.id }

    fun byId(id: String): HomeplaysBroad? = index[id]

    /** The broad interests shown before the user asks for the rest of the list. */
    val firstPage: List<HomeplaysBroad> = broad.filterNot { it.id == "something-else" }.take(8)

    /** The broad interests for "More interests", including the custom one. */
    val all: List<HomeplaysBroad> = broad
}
