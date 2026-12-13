/*
 * $Id$
 * $URL$
 * 
 * ====================================================================
 * Ikasan Enterprise Integration Platform
 * 
 * Distributed under the Modified BSD License.
 * Copyright notice: The copyright for this software and a full listing 
 * of individual contributors are as shown in the packaged copyright.txt 
 * file. 
 * 
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without 
 * modification, are permitted provided that the following conditions are met:
 *
 *  - Redistributions of source code must retain the above copyright notice, 
 *    this list of conditions and the following disclaimer.
 *
 *  - Redistributions in binary form must reproduce the above copyright notice, 
 *    this list of conditions and the following disclaimer in the documentation 
 *    and/or other materials provided with the distribution.
 *
 *  - Neither the name of the ORGANIZATION nor the names of its contributors may
 *    be used to endorse or promote products derived from this software without 
 *    specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" 
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE 
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE 
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE 
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL 
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR 
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER 
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE 
 * USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 * ====================================================================
 */
package org.ikasan.serialiser.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Map;

import org.ikasan.spec.serialiser.Converter;
import org.ikasan.spec.serialiser.Serialiser;

import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.KryoException;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.io.Output;
import com.esotericsoftware.kryo.pool.KryoPool;


/**
 * Implementation of an Ikasan Serialiser for the serialisation/deserialisation of object to and from byte[].
 * 
 * @author Ikasan Development Team
 * 
 */
public class GenericKryoToBytesSerialiser<T> implements Serialiser<T,byte[]>
{
    /** pool of kryo instanances */
    private KryoPool pool;
    private Map<Class, Converter> converters;

    /**
     * Constructor
     * @param pool
     */
    public GenericKryoToBytesSerialiser(KryoPool pool,  Map<Class, Converter> converters)
    {
        this.pool = pool;
        if(pool == null)
        {
            throw new IllegalArgumentException("pool cannot be 'null'");
        }
        this.converters = converters;
    }

    /**
     * Serialise the incoming object to a byte[]
     * @param source
     * @return
     */
    @Override
    public byte[] serialise(T source)
    {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        Output output = new Output(byteArrayOutputStream);
        Kryo kryo = pool.borrow();

        try
        {
        	Converter converter = this.getConverter(source.getClass());
        	
        	if(converter != null)
        	{
        		Object newObject = converter.convert(source);
        		kryo.writeClassAndObject(output, newObject);
        	}
        	else
        	{
        		kryo.writeClassAndObject(output, source);
        	}
            
            output.flush();
            return byteArrayOutputStream.toByteArray();
        }
        finally
        {
            pool.release(kryo);
        }
    }

    /**
     * Serialise the incoming object to a byte[] of at most <code>maxBytes</code>.
     * <p>
     * The serialised form is written into a buffer that never grows beyond <code>maxBytes</code>, so memory use is
     * bounded by the limit and not by the size of the source. A cut-off serialised form cannot be deserialised, so
     * when the source does not fit, nothing is returned.
     *
     * @param source the object to serialise
     * @param maxBytes the largest serialised form to return, in bytes; must be greater than 0
     * @return the serialised form, or <code>null</code> if it would be larger than <code>maxBytes</code>
     */
    public byte[] serialise(T source, int maxBytes)
    {
        if(maxBytes <= 0)
        {
            throw new IllegalArgumentException("maxBytes must be greater than 0, but was [" + maxBytes + "]");
        }

        Output output = new SizeLimitedOutput(Math.min(4096, maxBytes), maxBytes);
        Kryo kryo = pool.borrow();

        try
        {
            Converter converter = this.getConverter(source.getClass());
            kryo.writeClassAndObject(output, converter != null ? converter.convert(source) : source);
            return output.toBytes();
        }
        catch(KryoException e)
        {
            if(isSizeExceeded(e))
            {
                return null;
            }
            throw e;
        }
        finally
        {
            pool.release(kryo);
        }
    }

    /**
     * Kryo wraps exceptions thrown while writing a field, so look for the size limit anywhere in the cause chain.
     */
    private static boolean isSizeExceeded(Throwable throwable)
    {
        for(Throwable cause = throwable; cause != null; cause = cause.getCause())
        {
            if(cause instanceof SizeExceededException)
            {
                return true;
            }
            if(cause.getCause() == cause)
            {
                return false;
            }
        }
        return false;
    }

    /**
     * An Output that reports reaching its maximum capacity with its own exception, so that it can be told apart
     * from any other serialisation failure.
     */
    private static class SizeLimitedOutput extends Output
    {
        SizeLimitedOutput(int bufferSize, int maxBufferSize)
        {
            super(bufferSize, maxBufferSize);
        }

        @Override
        protected boolean require(int required) throws KryoException
        {
            if(required > this.maxCapacity - this.position)
            {
                throw new SizeExceededException();
            }
            return super.require(required);
        }
    }

    /**
     * Thrown when the serialised form would be larger than the limit.
     */
    private static class SizeExceededException extends KryoException
    {
        SizeExceededException()
        {
            super("Serialised form is larger than the limit");
        }

        @Override
        public synchronized Throwable fillInStackTrace()
        {
            return this;
        }
    }

    /**
     * Deserialise the byte[] back to its instantiated object.
     * @param source
     * @return
     */
    @Override
    public T deserialise(byte[] source)
    {
    	byte[] cloneSource = source.clone();
        Input input = new Input(new ByteArrayInputStream(cloneSource));
        Kryo kryo=pool.borrow();

        try
        {
            return (T)kryo.readClassAndObject(input);
        }
        finally
        {
            pool.release(kryo);
        }
    }
    
    /**
     * Helper method to get the appropriate converter.
     * 
     * @param cls
     * @return
     */
    private Converter getConverter(Class cls)
    {
    	if(this.converters == null)
    	{
    		return null;
    	}

    	Converter converter = this.converters.get(cls);
    	
    	if(converter == null)
    	{
    		Class interfaceClasses[] = cls.getInterfaces();
    		
    		for(Class interfaceClass: interfaceClasses)
    		{
    			converter = this.converters.get(interfaceClass);
    			
    			if(converter != null)
    	    	{
    				return converter;
    	    	}
    		}
    	}
    	
    	return converter;
    }

}
