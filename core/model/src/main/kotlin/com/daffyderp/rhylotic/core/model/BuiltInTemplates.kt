package com.daffyderp.rhylotic.core.model

/**
 * The starter templates, carried over unchanged from Libraries 2 (its built-in list),
 * so notes made from them look the same in both apps. Generated from the legacy
 * bundle by tools/extract_templates.js; edit there and regenerate rather than by hand.
 */
object BuiltInTemplates {
    val all: List<NoteTemplate> = listOf(
        NoteTemplate(id = "b:meeting", name = "Meeting notes", description = "Agenda, notes, decisions and action items", newTitle = "{{ask:Meeting}} {{date:MMM D}}", category = "Work", keywords = "minutes agenda actions", props = mapOf("date" to "{{date:YYYY-MM-DD}}"), builtIn = true,
            body = """| Meeting | {{ask:Meeting}} |
| --- | --- |
| Time | {{time}} |
| Where | |
| Who | |

## Agenda
1. {{cursor}}
2.
3.

## Notes
-

> [!tip] Decisions
> What was agreed, and who it affects.

## Action items
| Task | Owner | Due |
| --- | --- | --- |
| | | |
| | | |
| | | |

## Next meeting
-
"""),
        NoteTemplate(id = "b:one-on-one", name = "One-on-one", description = "Check in, wins, blockers and follow-ups", newTitle = "1:1 {{date:MMM D}}", category = "Work", keywords = "1:1 check in manager", props = emptyMap(), builtIn = true,
            body = """> [!note] {{date}}
> A regular check-in. Bring anything on your mind.

## How are things?
- {{cursor}}

## Wins since last time
-

## Blockers
-

## Topics
| Topic | Raised by | Outcome |
| --- | --- | --- |
| | | |
| | | |

## Follow-ups
- [ ] 
- [ ] 
"""),
        NoteTemplate(id = "b:project", name = "Project plan", description = "Goal, milestones, tasks, risks and contacts", newTitle = "{{ask:Project name}}", category = "Work", keywords = "plan milestones roadmap", props = emptyMap(), builtIn = true,
            body = """> [!note] Goal
> What does done look like for **{{ask:Project name}}**? Describe it in a sentence or two.

| Owner | Start | Due | Status |
| --- | --- | --- | --- |
| | {{date:MMM D, YYYY}} | | Not started |

## Milestones
| Milestone | Date | Done |
| --- | --- | --- |
| Plan agreed | | |
| First version | | |
| Finished | | |

## Tasks
- [ ] {{cursor}}
- [ ] 
- [ ] 

> [!warning] Risks
> What could get in the way, and what to do about it.

## People
| Name | Role | Contact |
| --- | --- | --- |
| | | |

## Notes and links
-
"""),
        NoteTemplate(id = "b:todo", name = "To-do list", description = "Today, this week and someday, by priority", newTitle = "To-do {{date:MMM D}}", category = "Work", keywords = "tasks checklist todo", props = emptyMap(), builtIn = true,
            body = """> [!tip] Today's focus
> The one thing that would make today a good day:

## Must do
- [ ] {{cursor}}
- [ ] 
- [ ] 

## Should do
- [ ] 
- [ ] 

## Could do
- [ ] 
- [ ] 

---

## Waiting on
| What | Who | Since |
| --- | --- | --- |
| | | {{date:MMM D}} |

## Done
- [x] Wrote this list
"""),
        NoteTemplate(id = "b:brainstorm", name = "Brainstorm", description = "Question, wild ideas, the best ones and next steps", newTitle = "Brainstorm {{date:MMM D}}", category = "Work", keywords = "ideas mind storm", props = emptyMap(), builtIn = true,
            body = """> [!note] The question
> {{ask:What are you brainstorming?}}

## Ground rules
- Every idea counts. Sort them later.
- Go for quantity, then pick.

## Ideas
- {{cursor}}
-
-
-
-

## Best ideas
| Idea | Why it could work | Effort |
| --- | --- | --- |
| | | Low |
| | | Medium |
| | | High |

> [!tip] Next step
> Pick one idea and try it this week.
"""),
        NoteTemplate(id = "b:pros-cons", name = "Pros and cons", description = "Weigh both sides and score them", newTitle = "Pros and cons: {{ask:What are you weighing up?}}", category = "Work", keywords = "compare weigh options", props = emptyMap(), builtIn = true,
            body = """> [!note] Weighing up
> {{ask:What are you weighing up?}}

| Pros | Cons |
| --- | --- |
| | |
| | |
| | |
| | |

## How much does each matter?
| Point | Pro or con | Weight (1 to 5) |
| --- | --- | --- |
| | | |
| | | |
| | | |

> [!tip] Gut check
> If you had to decide right now, which way would you go?

## Verdict
- {{cursor}}
"""),
        NoteTemplate(id = "b:decision", name = "Decision", description = "The question, options, choice and why", newTitle = "Decision: {{ask:What needs deciding?}}", category = "Work", keywords = "choose choice option", props = emptyMap(), builtIn = true,
            body = """| Decision | {{ask:What needs deciding?}} |
| --- | --- |
| Date | {{date}} |
| Decided by | |
| Status | Open |

## Background
- {{cursor}}

## Options
| Option | Good | Not so good |
| --- | --- | --- |
| A | | |
| B | | |
| C | | |

> [!tip] We chose
> Option ... because ...

> [!warning] What would change our mind
> Anything that would make us look at this again.

## Follow-up
- [ ] Tell everyone affected
- [ ] Check back in a month
"""),
        NoteTemplate(id = "b:weekly-planner", name = "Weekly planner", description = "Priorities and a plan for each day", newTitle = "Week of {{date:MMM D}}", category = "Work", keywords = "week plan schedule agenda", props = emptyMap(), builtIn = true,
            body = """> [!tip] This week's priorities
> 1.
> 2.
> 3.

| Day | Plan | Done |
| --- | --- | --- |
| Monday | | |
| Tuesday | | |
| Wednesday | | |
| Thursday | | |
| Friday | | |
| Weekend | | |

## Appointments
- {{cursor}}

## Notes
-
"""),
        NoteTemplate(id = "b:journal", name = "Daily journal", description = "Mood, gratitude, the day and tomorrow", newTitle = "Journal {{date:YYYY-MM-DD}}", category = "Personal", keywords = "diary daily log", props = emptyMap(), builtIn = true,
            body = """> [!note] {{date}}
> Written at {{time}}

| Mood | Energy | Sleep |
| --- | --- | --- |
| | | |

## Grateful for
1. {{cursor}}
2.
3.

## Today
-

## What went well
-

## What I learned
-

> [!tip] Tomorrow
> The one thing I want to get done:
"""),
        NoteTemplate(id = "b:daily-note", name = "Daily note", description = "Plan, notes and wins for one day (used for daily notes)", newTitle = "{{date:YYYY-MM-DD}}", category = "Personal", keywords = "day today journal daily", props = emptyMap(), builtIn = true,
            body = """## Plan
- [ ] {{cursor}}

## Notes
-

## Wins
-
"""),
        NoteTemplate(id = "b:weekly-note", name = "Weekly note", description = "Goals for the week and how it went (used for weekly notes)", newTitle = "Week of {{date:MMM D, YYYY}}", category = "Personal", keywords = "week plan review weekly", props = emptyMap(), builtIn = true,
            body = """## This week's goals
- [ ] {{cursor}}
- [ ] 
- [ ] 

## Notes
-

> [!tip] At the end of the week
> What went well, and what to change next week.
"""),
        NoteTemplate(id = "b:monthly-note", name = "Monthly note", description = "Goals, highlights and a look back (used for monthly notes)", newTitle = "{{date:MMMM YYYY}}", category = "Personal", keywords = "month plan review monthly", props = emptyMap(), builtIn = true,
            body = """## Goals for the month
1. {{cursor}}
2.
3.

## Highlights
-

## Looking back
| Went well | To change |
| --- | --- |
| | |
"""),
        NoteTemplate(id = "b:gratitude", name = "Gratitude log", description = "Three good things, every day", newTitle = "Gratitude {{date:MMM D}}", category = "Personal", keywords = "thanks thankful", props = emptyMap(), builtIn = true,
            body = """> [!tip] {{date}}
> Small things count.

## Three good things
1. {{cursor}}
2.
3.

## Someone I'm thankful for
-

## A moment I want to remember
-
"""),
        NoteTemplate(id = "b:weekly-review", name = "Weekly review", description = "Look back, tidy up and plan the next week", newTitle = "Week of {{date-6:MMM D}}", category = "Personal", keywords = "review reflect week", props = emptyMap(), builtIn = true,
            body = """> [!note] {{date-6:MMMM D}} to {{date:MMMM D, YYYY}}
> Take twenty minutes. Look back, then plan.

## Wins
- {{cursor}}

## What didn't go to plan
-

## Lessons
-

## Tidy up
- [ ] Empty the inbox
- [ ] Look at the calendar for next week
- [ ] Check the to-do list
- [ ] File loose notes

## Next week
| Priority | Why it matters |
| --- | --- |
| | |
| | |
| | |
"""),
        NoteTemplate(id = "b:goals", name = "Goal tracker", description = "A goal, why it matters, milestones and progress", newTitle = "Goal: {{ask:What's the goal?}}", category = "Personal", keywords = "target resolution aim", props = emptyMap(), builtIn = true,
            body = """> [!tip] The goal
> **{{ask:What's the goal?}}**
> By when:

## Why it matters
- {{cursor}}

## Milestones
| Milestone | Target date | Done |
| --- | --- | --- |
| | | |
| | | |
| | | |

## This week's steps
- [ ] 
- [ ] 
- [ ] 

## Progress log
| Date | What I did | How it went |
| --- | --- | --- |
| {{date:MMM D}} | Set the goal | |

> [!warning] Obstacles
> What might stop me, and what I'll do about it.
"""),
        NoteTemplate(id = "b:habits", name = "Habit tracker", description = "A week of habits at a glance", newTitle = "Habits: week of {{date:MMM D}}", category = "Personal", keywords = "routine streak daily", props = emptyMap(), builtIn = true,
            body = """> [!note] Week of {{date:MMMM D}}
> Put an x under a habit on the days you do it. Rename the columns to your own.

| Day | Water | Move | Read | Sleep |
| --- | --- | --- | --- | --- |
| Mon | | | | |
| Tue | | | | |
| Wed | | | | |
| Thu | | | | |
| Fri | | | | |
| Sat | | | | |
| Sun | | | | |

## Daily habits
Tick one each day: it comes back tomorrow, and its streak grows while you keep it up.
- [ ] Drink water [due:: {{date:YYYY-MM-DD}}] [repeat:: every day]
- [ ] Move for 20 minutes [due:: {{date:YYYY-MM-DD}}] [repeat:: every day]
- [ ] Read 10 pages [due:: {{date:YYYY-MM-DD}}] [repeat:: every weekday]

## How did it go?
- {{cursor}}

> [!tip] Keep it easy
> Make the habit so small it's hard to skip.
"""),
        NoteTemplate(id = "b:contact", name = "Contact", description = "Phone, email, address, birthday and notes", newTitle = "{{ask:Name}}", category = "Personal", keywords = "person people address phone", props = mapOf("birthday" to ""), builtIn = true,
            body = """| Contact | {{ask:Name}} |
| --- | --- |
| Phone | {{ask:Phone}} |
| Email | {{ask:Email}} |
| Address | |
| Works at | |

## How we know each other
- {{cursor}}

## Family and interests
-

## Notes
| Date | What we talked about |
| --- | --- |
| {{date:MMM D, YYYY}} | |

## Keep in touch
- [ ] Send a hello
"""),
        NoteTemplate(id = "b:gifts", name = "Gift ideas", description = "Ideas by person, budget and what you gave", newTitle = "Gift ideas", category = "Personal", keywords = "presents birthday christmas", props = emptyMap(), builtIn = true,
            body = """> [!tip] Keep it handy
> Add ideas the moment you hear them.

## Ideas
| For | Idea | Price | Where |
| --- | --- | --- | --- |
| | | | |
| | | | |
| | | | |

## Coming up
| Occasion | Date | Budget |
| --- | --- | --- |
| | | |

## Already given
| For | Gift | When |
| --- | --- | --- |
| | | |

## Notes
- {{cursor}}
"""),
        NoteTemplate(id = "b:story-hub", name = "Story hub", description = "The home note of a story: premise, cast, places, chapters, threads and goals, all linked", newTitle = "{{ask:Working title}}", category = "Writing", keywords = "novel fiction book plot outline story bible worldbuilding", props = emptyMap(), builtIn = true,
            body = """> [!note] {{ask:Working title}}
> **One line:** {{ask:The story in one sentence}}
> #story

| Genre | POV | Tense | Target length |
| --- | --- | --- | --- |
| | | | |

## Premise
{{cursor}}

## The rules of this world
- What's possible, what isn't, and what it costs:
-

## Cast
> Type [[ and a name to link a character; tapping the link makes their note (use the Character template).
- [[{{ask:Main character}}]]: who they are in a few words
- 

## Places
- 

## Chapters
| # | Chapter | Status | Words |
| --- | --- | --- | --- |
| 1 | [[Chapter 1]] | Idea | 0 |
| 2 | [[Chapter 2]] | Idea | 0 |
| 3 | [[Chapter 3]] | Idea | 0 |

## Threads to keep track of
> [!warning] Open questions
> Promises made to the reader that still need paying off:
> -

## Themes and motifs
-

## Writing goals
- [ ] Outline the first act
- [ ] Draft [[Chapter 1]]
- [ ] Reread and run Story tools > Continuity check

> [!tip] Using the AI
> In any note of this story: AI menu > Story tools (continuity, characters, names, tension, what's next). Ask the note's chat "what doesn't add up so far?"
"""),
        NoteTemplate(id = "b:story-character", name = "Character", description = "Want, need, flaw, voice, arc and relationships, linked to the story", newTitle = "{{ask:Character name}}", category = "Writing", keywords = "person cast protagonist antagonist profile", props = emptyMap(), builtIn = true,
            body = """> [!note] {{ask:Character name}}
> **Role:** {{ask:Role in the story}} · in [[{{ask:Story}}]]
> #story #character

| Age | Looks | First appears |
| --- | --- | --- |
| | | [[Chapter 1]] |

## What they want
{{cursor}}

## What they need (and don't see)
-

## Flaw and fear
-

## Voice
- How they talk:
- A line only they would say:

## Arc
| Beginning | Turning point | End |
| --- | --- | --- |
| | | |

## Relationships
- 

## Facts to keep straight
- 
"""),
        NoteTemplate(id = "b:story-chapter", name = "Chapter or scene", description = "Goal, conflict, outcome, beats and continuity, linked to the cast", newTitle = "Chapter {{ask:Chapter number}}", category = "Writing", keywords = "scene draft beats outline", props = emptyMap(), builtIn = true,
            body = """> [!note] Chapter {{ask:Chapter number}} of [[{{ask:Story}}]]
> **POV:** · **Where:** · **When:**
> #story #chapter

| Goal | Conflict | Outcome |
| --- | --- | --- |
| | | |

## Beats
- [ ] {{cursor}}
- [ ] 
- [ ] 

## Draft


## Continuity
- Who knows what by the end:
- Changed since last chapter:

> [!tip] Before moving on
> AI menu > Story tools > Continuity check, and What's next for ideas.
"""),
        NoteTemplate(id = "b:story-place", name = "Place", description = "A location: senses, history, who's there, rules", newTitle = "{{ask:Place name}}", category = "Writing", keywords = "location setting worldbuilding map", props = emptyMap(), builtIn = true,
            body = """> [!note] {{ask:Place name}}
> In [[{{ask:Story}}]]
> #story #place

## First impression
- Sight: {{cursor}}
- Sound:
- Smell:

## History
-

## Who's here
- 

## Rules and dangers
-

## Scenes set here
- 
"""),
        NoteTemplate(id = "b:budget", name = "Budget", description = "Income, spending by category and savings", newTitle = "Budget {{date:MMMM YYYY}}", category = "Home and money", keywords = "money spending finance", props = emptyMap(), builtIn = true,
            body = """> [!note] {{date:MMMM YYYY}}
> Planned is the plan. Spent is what really went out.

## Income
| Source | Planned | Actual |
| --- | --- | --- |
| Pay | | |
| Other | | |
| **Total** | | |

## Spending
| Category | Planned | Spent | Left |
| --- | --- | --- | --- |
| Home | | | |
| Bills | | | |
| Food | | | |
| Transport | | | |
| Health | | | |
| Fun | | | |
| Other | | | |
| **Total** | | | |

## Saving
| Goal | This month | Saved so far |
| --- | --- | --- |
| Emergency fund | | |
| | | |

> [!tip] Notes for next month
> What to change next time: {{cursor}}
"""),
        NoteTemplate(id = "b:shopping", name = "Shopping list", description = "Grouped by aisle so you shop in one pass", newTitle = "Shopping {{date:MMM D}}", category = "Home and money", keywords = "groceries store list", props = emptyMap(), builtIn = true,
            body = """## Fruit and vegetables
- [ ] {{cursor}}
- [ ] 

## Bread and dairy
- [ ] 
- [ ] 

## Meat and fish
- [ ] 

## Cupboard
- [ ] 
- [ ] 

## Frozen
- [ ] 

## Home and personal
- [ ] 

> [!tip] Before you go
> Check the fridge and the cupboard.
"""),
        NoteTemplate(id = "b:meal-plan", name = "Meal plan", description = "A week of meals and what to buy", newTitle = "Meals: week of {{date:MMM D}}", category = "Home and money", keywords = "food dinner menu", props = emptyMap(), builtIn = true,
            body = """| Day | Breakfast | Lunch | Dinner |
| --- | --- | --- | --- |
| Monday | | | |
| Tuesday | | | |
| Wednesday | | | |
| Thursday | | | |
| Friday | | | |
| Saturday | | | |
| Sunday | | | |

## To buy
- [ ] {{cursor}}
- [ ] 

> [!tip] Cook once, eat twice
> Plan one dinner that makes leftovers for lunch.
"""),
        NoteTemplate(id = "b:recipe", name = "Recipe", description = "Ingredients, steps, timings and notes", newTitle = "{{ask:Dish}}", category = "Home and money", keywords = "cook cooking food dish", props = emptyMap(), builtIn = true,
            body = """| Serves | Prep | Cook | Total |
| --- | --- | --- | --- |
| 4 | 15 min | 30 min | 45 min |

## Ingredients
- [ ] {{cursor}}
- [ ] 
- [ ] 
- [ ] 

## Steps
1.
2.
3.

> [!tip] Tips
> Swaps, timings and what to watch for.

## Notes
| Made on | How it went |
| --- | --- |
| | |

Source:
"""),
        NoteTemplate(id = "b:home-maintenance", name = "Home maintenance", description = "Jobs by season, a log and who to call", newTitle = "Home maintenance", category = "Home and money", keywords = "house repairs chores", props = emptyMap(), builtIn = true,
            body = """> [!warning] Safety first
> Turn off power or water before any repair.

## This season
- [ ] Test smoke and carbon monoxide alarms
- [ ] Change the furnace or air filter
- [ ] Clean the gutters
- [ ] Check for leaks under sinks
- [ ] {{cursor}}

## Every year
| Job | Month | Last done |
| --- | --- | --- |
| Service the heating | October | |
| Clean the dryer vent | March | |
| Check the roof | April | |

## Repair log
| Date | What | Who | Cost |
| --- | --- | --- | --- |
| | | | |

## Who to call
| For | Name | Phone |
| --- | --- | --- |
| Plumber | | |
| Electrician | | |
"""),
        NoteTemplate(id = "b:trip", name = "Trip plan", description = "Dates, bookings, day-by-day plan and budget", newTitle = "Trip to {{ask:Where to?}}", category = "Travel and events", keywords = "travel holiday vacation itinerary", props = mapOf("start" to "", "end" to ""), builtIn = true,
            body = """| Trip | {{ask:Where to?}} |
| --- | --- |
| Who's going | |

## Bookings
| What | Details | Confirmation |
| --- | --- | --- |
| Travel there | | |
| Stay | | |
| Travel home | | |

## Day by day
| Day | Plan |
| --- | --- |
| Day 1 | |
| Day 2 | |
| Day 3 | |

## Want to see
- {{cursor}}

## Budget
| Item | Estimate | Spent |
| --- | --- | --- |
| Travel | | |
| Stay | | |
| Food | | |
| Activities | | |

> [!warning] Before leaving
> - [ ] Passport and tickets
> - [ ] Tell the bank
"""),
        NoteTemplate(id = "b:packing", name = "Packing list", description = "Everything to bring, checked off as you pack", newTitle = "Packing list", category = "Travel and events", keywords = "travel suitcase bag", props = emptyMap(), builtIn = true,
            body = """> [!tip] Pack the night before
> Tick things off as they go in the bag.

## Documents
- [ ] ID or passport
- [ ] Tickets
- [ ] Wallet and cards

## Clothes
- [ ] Tops
- [ ] Trousers or skirts
- [ ] Underwear and socks
- [ ] Sleepwear
- [ ] Jacket

## Toiletries
- [ ] Toothbrush and toothpaste
- [ ] Medicines
- [ ] Sunscreen

## Tech
- [ ] Phone and charger
- [ ] Headphones

## Extras
- [ ] {{cursor}}
"""),
        NoteTemplate(id = "b:event", name = "Event plan", description = "Details, guests, schedule, tasks and budget", newTitle = "{{ask:Event}}", category = "Travel and events", keywords = "party wedding birthday celebration", props = mapOf("date" to ""), builtIn = true,
            body = """| Event | {{ask:Event}} |
| --- | --- |
| Time | |
| Place | |
| Guests | |

## Schedule
| Time | What happens |
| --- | --- |
| | Guests arrive |
| | |
| | Wrap up |

## To do
- [ ] Send invitations
- [ ] Book the place
- [ ] Order food and drinks
- [ ] {{cursor}}

## Guest list
| Name | Coming | Notes |
| --- | --- | --- |
| | | |
| | | |

## Budget
| Item | Estimate | Actual |
| --- | --- | --- |
| Venue | | |
| Food | | |
| Decorations | | |

> [!tip] On the day
> Keep a copy of this page on your phone.
"""),
        NoteTemplate(id = "b:class", name = "Class notes", description = "Key ideas, notes, questions and summary", newTitle = "{{ask:Class}} {{date:MMM D}}", category = "Learning", keywords = "school lecture lesson cornell", props = emptyMap(), builtIn = true,
            body = """| Class | {{ask:Class}} |
| --- | --- |
| Date | {{date}} |
| Topic | |

## Key ideas
- {{cursor}}

## Notes
-

> [!note] Definitions
> - **Term**: meaning

## Questions
- [ ] 

> [!tip] Summary
> The lesson in two sentences:

## Homework
- [ ] 
"""),
        NoteTemplate(id = "b:study", name = "Study guide", description = "Topics, confidence, practice and exam plan", newTitle = "Study guide: {{ask:Subject}}", category = "Learning", keywords = "exam revision test", props = emptyMap(), builtIn = true,
            body = """> [!note] {{ask:Subject}}
> Exam on

## Topics
| Topic | Confidence | Review again |
| --- | --- | --- |
| | Low | |
| | Medium | |
| | High | |

## Must remember
- {{cursor}}

## Practice questions
1.
2.
3.

> [!warning] Common mistakes
> Easy ways to lose marks.

## Study plan
- [ ] Read notes
- [ ] Make flash cards
- [ ] Do a practice test
- [ ] Review weak topics
"""),
        NoteTemplate(id = "b:book", name = "Book notes", description = "Details, summary, favorite quotes and takeaways", newTitle = "{{ask:Book title}}", category = "Learning", keywords = "reading summary review", props = emptyMap(), builtIn = true,
            body = """| Book | {{ask:Book title}} |
| --- | --- |
| Author | {{ask:Author}} |
| Started | {{date:MMM D, YYYY}} |
| Finished | |
| Rating | out of 5 |

## In one sentence
- {{cursor}}

## Key ideas
1.
2.
3.

> [!note] Favorite quotes
> Copy the lines worth keeping, with page numbers.

## How I'll use this
- [ ] 

## Related
-
"""),
        NoteTemplate(id = "b:reading-list", name = "Reading list", description = "Want to read, reading now and finished", newTitle = "Reading list", category = "Learning", keywords = "books to read", props = emptyMap(), builtIn = true,
            body = """## Reading now
| Title | Author | Started |
| --- | --- | --- |
| | | |

## Want to read
- [ ] {{cursor}}
- [ ] 
- [ ] 

## Finished
| Title | Author | Rating | Finished |
| --- | --- | --- | --- |
| | | | |

> [!tip] Recommended by friends
> Who suggested what.
"""),
        NoteTemplate(id = "b:workout", name = "Workout log", description = "Exercises, sets, reps and how it felt", newTitle = "Workout {{date:MMM D}}", category = "Health and leisure", keywords = "exercise gym fitness training", props = emptyMap(), builtIn = true,
            body = """| Date | Type | Duration |
| --- | --- | --- |
| {{date:ddd, MMM D}} | | |

> [!warning] Warm up first
> Five minutes of easy movement before you start.

## Exercises
| Exercise | Sets | Reps | Weight |
| --- | --- | --- | --- |
| | | | |
| | | | |
| | | | |
| | | | |

## Cardio
| Activity | Time | Distance |
| --- | --- | --- |
| | | |

## How it felt
- {{cursor}}

> [!tip] Next time
> What to change next session.
"""),
        NoteTemplate(id = "b:watch-log", name = "Movie and show log", description = "What you watched, ratings and what's next", newTitle = "Movie and show log", category = "Health and leisure", keywords = "movies films tv series watchlist", props = emptyMap(), builtIn = true,
            body = """## Watched
| Title | Type | Date | Rating |
| --- | --- | --- | --- |
| | Movie | {{date:MMM D}} | |
| | Show | | |
| | | | |

## Watching now
| Show | Season | Episode |
| --- | --- | --- |
| | | |

## Want to watch
- [ ] {{cursor}}
- [ ] 
- [ ] 

> [!tip] Favorites this year
> The ones worth watching again.
"""),
    )

    fun byId(id: String): NoteTemplate? = all.firstOrNull { it.id == id }
}
