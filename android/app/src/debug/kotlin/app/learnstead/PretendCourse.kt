package app.learnstead

import app.learnstead.data.StartQuestion
import app.learnstead.data.StudySetContent
import app.learnstead.data.TopicDraft
import org.json.JSONObject

/** A school course in Biology, written by hand, so that the class can be tried without the server. */
internal object PretendCourse {
    val topics = listOf(
        "Characteristics of living things" to "Living things", "Cells and their parts" to "Cells", "Movement in and out of cells" to "In and out", "Enzymes" to "Enzymes",
        "Food and digestion" to "Food", "Plant nutrition" to "Plants", "Blood and the heart" to "Blood", "Breathing and gas exchange" to "Breathing",
        "Nerves and senses" to "Nerves", "Inheritance" to "Genes", "Evolution" to "Evolution", "Organisms and their environment" to "Ecology",
    ).map { (title, short) -> TopicDraft(title, "What you need to know about ${title.lowercase()}.", short) }

    val questions = listOf(
        StartQuestion(0, "Which of these is alive?", listOf("A mushroom", "A river", "A car", "A crystal"), 0, "A mushroom grows, feeds and makes new mushrooms."),
        StartQuestion(1, "Which part of a cell holds the DNA?", listOf("The nucleus", "The membrane", "The cytoplasm", "The cell wall"), 0, "The DNA is in the nucleus."),
        StartQuestion(2, "What is osmosis about?", listOf("Water that moves through a membrane", "Food that is digested", "Air that is breathed in", "Light that is taken in"), 0, "Water moves through a membrane."),
        StartQuestion(3, "What does an enzyme do?", listOf("It speeds up a reaction", "It stores energy", "It carries oxygen", "It kills germs"), 0, "Enzymes speed up reactions."),
        StartQuestion(5, "Which gas do plants take in to make food?", listOf("Carbon dioxide", "Oxygen", "Nitrogen", "Helium"), 0, "Plants use carbon dioxide."),
    )

    /** The lesson for a topic, or null for the topics without one. */
    fun lesson(title: String): StudySetContent? {
        val json = JSONObject(when (title) { topics[0].title -> LIVING; topics[1].title -> CELLS; else -> return null })
        val pages = StudySetContent.parsePages(json)
        return StudySetContent.parse(json, pages)
    }

    private const val LIVING = """{"title":"Characteristics of living things","pages":[
{"pageNumber":1,"text":"What is Biology?\nBiology is the study of living things. A plant, a fish and a cat are alive. A stone, a cloud and a chair are not alive."},
{"pageNumber":2,"text":"What living things do\nLiving things feed to get energy and materials. They use the food to grow. They reproduce, which means that they make new living things of the same kind."},
{"pageNumber":3,"text":"They notice and react\nLiving things sense changes around them, which is called sensitivity. A plant turns its leaves to the light. A cat hears a noise and turns its head. Movement is an action that changes a position or a place."},
{"pageNumber":4,"text":"Energy inside the body\nRespiration releases energy from food inside the cells. Excretion removes waste, such as carbon dioxide. Without respiration a living thing has no energy to move or grow."}],
"notes":[{"heading":"What is Biology?","bullets":["Biology is the study of living things.","A stone, a cloud and a chair are not alive."],"sourcePage":1},
{"heading":"What living things do","bullets":["Living things feed, grow and reproduce.","Reproduce means to make new living things of the same kind."],"sourcePage":2},
{"heading":"They notice and react","bullets":["Sensitivity is sensing changes around you.","Movement changes a position or a place."],"sourcePage":3},
{"heading":"Energy inside the body","bullets":["Respiration releases energy from food.","Excretion removes waste, such as carbon dioxide."],"sourcePage":4}],
"flashcards":[
{"front":"What does Biology study?","back":"Living things","sourcePage":1,"supportingQuote":"Biology is the study of living things."},
{"front":"What does reproduce mean?","back":"To make new living things of the same kind","sourcePage":2,"supportingQuote":"they make new living things of the same kind"},
{"front":"Which word means sensing changes?","back":"Sensitivity","sourcePage":3,"supportingQuote":"Living things sense changes around them, which is called sensitivity."},
{"front":"What releases energy from food?","back":"Respiration","sourcePage":4,"supportingQuote":"Respiration releases energy from food inside the cells."},
{"front":"Which process removes waste?","back":"Excretion","sourcePage":4,"supportingQuote":"Excretion removes waste, such as carbon dioxide."},
{"front":"Why do living things feed?","back":"To get energy and materials","sourcePage":2,"supportingQuote":"Living things feed to get energy and materials."}],
"words":[
{"word":"Biology","meaning":"The study of living things","sourcePage":1,"supportingQuote":"Biology is the study of living things."},
{"word":"Reproduce","meaning":"Make new living things of the same kind","sourcePage":2,"supportingQuote":"they make new living things of the same kind"},
{"word":"Sensitivity","meaning":"Sensing changes around you","sourcePage":3,"supportingQuote":"Living things sense changes around them, which is called sensitivity."},
{"word":"Respiration","meaning":"Releases energy from food","sourcePage":4,"supportingQuote":"Respiration releases energy from food inside the cells."},
{"word":"Excretion","meaning":"Removes waste from the body","sourcePage":4,"supportingQuote":"Excretion removes waste, such as carbon dioxide."}],
"quizQuestions":[
{"question":"Which of these is alive?","choices":["A cloud","A fish","A stone","A chair"],"correctIndex":1,"explanation":"A fish feeds, grows and makes new fish. The others do none of this.","sourcePage":1,"supportingQuote":"A plant, a fish and a cat are alive."},
{"question":"What does a plant do when it turns its leaves to the light?","choices":["It reacts to a change","It removes waste","It reproduces","It breathes"],"correctIndex":0,"explanation":"The plant senses the light and reacts. This is sensitivity.","sourcePage":3,"supportingQuote":"A plant turns its leaves to the light."},
{"question":"Where does the energy for movement come from?","choices":["From waste","From sleep","From respiration","From the wind"],"correctIndex":2,"explanation":"Respiration releases energy from food inside the cells.","sourcePage":4,"supportingQuote":"Respiration releases energy from food inside the cells."},
{"question":"Which waste does the body remove?","choices":["Energy","Light","Food","Carbon dioxide"],"correctIndex":3,"explanation":"Excretion removes waste, such as carbon dioxide.","sourcePage":4,"supportingQuote":"Excretion removes waste, such as carbon dioxide."},
{"question":"What do living things use their food for?","choices":["To make stones","To grow","To make light","To stop moving"],"correctIndex":1,"explanation":"Food gives energy and materials, and living things use them to grow.","sourcePage":2,"supportingQuote":"They use the food to grow."}],
"boards":[
{"page":1,"say":"A plant grows, eats and makes new plants. A stone does none of this. Biology studies the living side.","simpler":"Ask one thing: can it grow by itself? If yes, it is most likely alive. That is what Biology is about.","drawing":{"shape":"compare","title":"What is Biology?","labels":["Alive","Not alive"],"items":["a plant","a fish","a cat"],"details":["a stone","a cloud","a chair"]}},
{"page":2,"say":"Food comes first. It gives energy and building materials, so the body can grow and later make new life.","simpler":"Think of a kitten: it drinks milk, it gets bigger, and one day it has kittens too.","drawing":{"shape":"cycle","title":"What living things do","labels":[],"items":["feed","grow","reproduce"],"details":[]}},
{"page":3,"say":"Living things notice what changes around them and then they do something about it. Even a plant does this, only slowly.","simpler":"You hear your name and look up. Noticing and answering, that is sensitivity.","drawing":{"shape":"steps","title":"Notice and react","labels":[],"items":["a noise","the cat hears it","it turns its head"],"details":[]}},
{"page":4,"say":"Respiration sets the energy in food free, inside every cell. The waste that is left has to go out.","simpler":"Your body burns food slowly, like a small fire. The smoke, carbon dioxide, goes out with your breath.","drawing":{"shape":"steps","title":"Energy from food","labels":[],"items":["food goes in","respiration sets energy free","waste goes out"],"details":[]}}]}"""

    private const val CELLS = """{"title":"Cells and their parts","pages":[
{"pageNumber":1,"text":"Inside a cell\nEvery living thing is made of cells. The nucleus holds the DNA and controls the cell. The membrane is a thin skin that lets things in and out. The cytoplasm is a jelly where most of the work happens."},
{"pageNumber":2,"text":"Plant and animal cells\nPlant cells have a cell wall that keeps them stiff. They also have chloroplasts, which make food with light. Animal cells have no cell wall and no chloroplasts, so they can change their shape."},
{"pageNumber":3,"text":"From cell to body\nMany cells of the same kind form a tissue. Different tissues form an organ, such as the heart. Organs that work together form an organ system."}],
"notes":[{"heading":"Inside a cell","bullets":["The nucleus holds the DNA and controls the cell.","The membrane lets things in and out.","Most of the work happens in the cytoplasm."],"sourcePage":1},
{"heading":"Plant and animal cells","bullets":["Only plant cells have a cell wall and chloroplasts."],"sourcePage":2},
{"heading":"From cell to body","bullets":["Cells form tissues, tissues form organs, organs form systems."],"sourcePage":3}],
"flashcards":[
{"front":"What controls the cell?","back":"The nucleus","sourcePage":1,"supportingQuote":"The nucleus holds the DNA and controls the cell."},
{"front":"What lets things in and out of a cell?","back":"The membrane","sourcePage":1,"supportingQuote":"The membrane is a thin skin that lets things in and out."},
{"front":"Where does most of the work happen?","back":"In the cytoplasm","sourcePage":1,"supportingQuote":"The cytoplasm is a jelly where most of the work happens."},
{"front":"What keeps a plant cell stiff?","back":"The cell wall","sourcePage":2,"supportingQuote":"Plant cells have a cell wall that keeps them stiff."},
{"front":"What makes food with light?","back":"Chloroplasts","sourcePage":2,"supportingQuote":"They also have chloroplasts, which make food with light."},
{"front":"What do many cells of the same kind form?","back":"A tissue","sourcePage":3,"supportingQuote":"Many cells of the same kind form a tissue."}],
"words":[
{"word":"Nucleus","meaning":"Holds the DNA and controls the cell","sourcePage":1,"supportingQuote":"The nucleus holds the DNA and controls the cell."},
{"word":"Membrane","meaning":"Thin skin that lets things in and out","sourcePage":1,"supportingQuote":"The membrane is a thin skin that lets things in and out."},
{"word":"Cytoplasm","meaning":"Jelly where the work happens","sourcePage":1,"supportingQuote":"The cytoplasm is a jelly where most of the work happens."},
{"word":"Chloroplast","meaning":"Makes food with light","sourcePage":2,"supportingQuote":"They also have chloroplasts, which make food with light."},
{"word":"Tissue","meaning":"Many cells of the same kind","sourcePage":3,"supportingQuote":"Many cells of the same kind form a tissue."}],
"quizQuestions":[
{"question":"Which part decides what goes in and out of a cell?","choices":["Nucleus","Membrane","Cytoplasm","Cell wall"],"correctIndex":1,"explanation":"The membrane is the thin skin of the cell. It lets things in and out.","sourcePage":1,"supportingQuote":"The membrane is a thin skin that lets things in and out."},
{"question":"What holds the DNA?","choices":["The nucleus","The jelly","The skin","The wall"],"correctIndex":0,"explanation":"The nucleus holds the DNA and controls the cell.","sourcePage":1,"supportingQuote":"The nucleus holds the DNA and controls the cell."},
{"question":"What do only plant cells have?","choices":["A nucleus","A membrane","Cytoplasm","Chloroplasts"],"correctIndex":3,"explanation":"Chloroplasts make food with light. Animal cells have none.","sourcePage":2,"supportingQuote":"They also have chloroplasts, which make food with light."},
{"question":"Why can animal cells change their shape?","choices":["They have no nucleus","They are bigger","They have no cell wall","They have more jelly"],"correctIndex":2,"explanation":"The stiff wall is missing, so the cell can change its shape.","sourcePage":2,"supportingQuote":"Animal cells have no cell wall and no chloroplasts, so they can change their shape."},
{"question":"What is the heart?","choices":["A cell","An organ","A tissue","An organ system"],"correctIndex":1,"explanation":"Different tissues form an organ, and the heart is one.","sourcePage":3,"supportingQuote":"Different tissues form an organ, such as the heart."}],
"boards":[
{"page":1,"say":"Every living thing is made of cells. The nucleus is the boss and tells the cell what to do.","simpler":"Think of a school: the nucleus is the head teacher, the membrane is the gate, and the cytoplasm is where the classes happen.","drawing":{"shape":"parts","title":"Inside a cell","labels":["the cell"],"items":["nucleus","membrane","cytoplasm"],"details":["holds the DNA","lets things in and out","the work happens here"]}},
{"page":2,"say":"Both have a nucleus and a membrane. Only the plant cell has a stiff wall and makes its own food.","simpler":"A plant cannot run to the kitchen. So its cells cook their own food with light, and a wall keeps them standing.","drawing":{"shape":"compare","title":"Plant or animal cell?","labels":["Plant","Animal"],"items":["cell wall","chloroplasts","stiff"],"details":["no cell wall","no chloroplasts","can change shape"]}},
{"page":3,"say":"One cell alone is small. Together, cells build bigger and bigger parts, up to a whole body.","simpler":"Bricks make a wall, walls make a room, rooms make a house. Cells do the same.","drawing":{"shape":"steps","title":"From cell to body","labels":[],"items":["cells","tissue","organ, like the heart","organ system"],"details":[]}}]}"""
}
