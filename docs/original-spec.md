# BP Monitor – original prompt

> Saved verbatim from the request that started the project.

Create a new web application, BP Monitor, for recording blood pressure readings. Use the same approach as other apps in this folder (energytracker, wordwang and portfolio-tracker). Copy the user login and authentication from portfolio-tracker, i.e. users can self-register with verification via email. No need for any admin account or admin screen though. On first registering, ask for the user's full name, date of birth and gender (Male/Female). Use an H2 database to store data. The app will have a simple UI with just a single page. Optimise for use on a mobile device. 

Users will start by creating a schedule. Show a form with start date (default to today) and end date (default to one week, so if today is a Monday, then the end date will be on Sunday). Add validation to ensure end date is not before start date. Past dates are allowed (for entering readings retrospectively). Show the day of the week in the date pickers. The form should also have a "Readings per day" drop-down with values between 1 and 12 (default 2). For each reading, display a time picker (e.g. if user selected 2 readings per day, then display two time pickers: "Reading 1 Time" and "Reading 2 Time". Fill the time pickers with sensible defaults based on waking hours. Next, the form should have a checkbox for "Email Reminders", a drop-down for them to choose how many minutes before to send the reminder (options: 5 minutes before, 10, 15, 20, 30, 45, 60 - default: 5 minutes), and an optional Notes box.

Users should be able to create multiple schedules as required, but reject with an error message if they try to create a schedule whose dates overlap with an existing schedule. Include a drop-down list of schedules on the main page, with options to Create a new schedule, Delete a schedule or Edit a schedule. Users can edit the start date or end date, but if there are existing readings outside of the new date range, then reject the edit with an error message. Users can only edit Number of readings per day/reading times if there are no existing readings. Can edit reminder on/off, time before, and notes. Schedules will be identified in the drop down using auto-created name based on the date range, e.g. Mon 14 Dec to Sun 20 Dec.

The system should automatically send reminder emails to the user as per their settings in the schedule. The email should have a link taking them straight to the section for entering the latest reading. The email should also have a link to turn off reminders.

Below the Schedules drop-down, the main page should display a table for the readings. There will be one row per day (show short format date, with day of week), and then a column for the time of each reading, e.g.

                 08:00     17:00
Thu 17-Dec-26    130/80    135/85
Fri 18-Dec-26    132/79    139/76
Sat 19-Dec-26    130/80    135/85
Sun 20-Dec-26    135/78    135/85
Mon 21-Dec-26    130/80    140/78
Tue 22-Dec-26    130/80    135/85
Wed 23-Dec-26    130/80    135/85

A reading is considered Missing if the current time is after when the next reading is due, e.g. if readings are scheduled for 8:00 and 17:00, show the 8:00 as missing once the time is after 17:00. Highlight missing readings in the table.

Include a row at the bottom of the table showing the average for each time period, and an overall average. Highlight cells containing the highest and lowest readings (max(avg(systolic+diastolic) and min) in red and green respectively)

Show a summary at the bottom of the table: e.g. 9 readings, 2 missing, 3 pending.

Show a "Show Timestamps" checkbox below the table. When selected, show next to each reading the actual date/time it was entered.

For schedules with a large number of daily readings, a horizontal scroll bar will be needed to see all entries, but for a standard one-week two readings per day schedule, the whole table should be visible without scrolling.

There should be a Mark As Complete button for the currently displayed schedule. Display a warning if there are missing or pending readings. After marking as complete, ask the user if they want to email the results. Provide a box for them to enter one or more email addresses. Send an email with the readings formatted in a table, together with the user's details: Name, DOB, M/F.

The Schedule form should include a Marked as Completed checkbox (can be checked or unchecked by the user). Also have an Email Results button there too (only enabled when Marked as Complete. If results have been emailed, display details here too, e.g. Latest results emailed to <recipients> on <date/time>.
 
Save this whole prompt as .md file in the project
