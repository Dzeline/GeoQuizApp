package com.example.geoquiz.di

import com.example.geoquiz.data.sms.SmsMessenger
import com.example.geoquiz.domain.repository.LocationLogRepository
import com.example.geoquiz.domain.repository.MessageRepository
import com.example.geoquiz.domain.repository.RiderRepository
import com.example.geoquiz.security.SecureChannel
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope

/** Gives [com.example.geoquiz.receivers.SmsReceiver] access to Hilt-managed objects. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SmsReceiverEntryPoint {
    fun messageRepository(): MessageRepository
    fun locationLogRepository(): LocationLogRepository
    fun riderRepository(): RiderRepository
    fun secureChannel(): SecureChannel
    fun smsMessenger(): SmsMessenger

    @ApplicationScope
    fun applicationScope(): CoroutineScope
}
