package app.hijricalendar.reminders

import android.app.job.JobParameters
import android.app.job.JobService
import app.hijricalendar.data.MonthStartsStore

/** Looks for a new announcement in the background. Reminders decides when. */
class AnnouncementJob : JobService() {
    override fun onStartJob(parameters: JobParameters): Boolean {
        MonthStartsStore.get(this).update {
            jobFinished(parameters, false)
            // After jobFinished, because planning the next job would stop this one.
            Reminders.refresh(this)
        }
        return true
    }

    /** Android needs the job to stop, for example because the connection was lost. Try again later. */
    override fun onStopJob(parameters: JobParameters) = true
}
